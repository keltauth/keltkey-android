# Dependency-verification metadata in `build-apk.yml`: manual checklist

Checks of the modes of `build`, the push job in `build-apk.yml` and the moved tests ([design](design.md)). They are
`TESTS.md` checks **376–384**. None needs a phone: they run on GitHub.

- **Before the merge, 376–379:** on this change's pull request and on two throwaway pull requests from branches of
  this repository into this change's branch, each closed and its branch deleted afterwards. The implementer runs them and reads the logs through
  the API (`gh api …/actions/…`). Each records the run URL and the duration of `build` (from the job's `started_at`
  and `completed_at`).
- **After the merge, 380–384:** they need this change on `main`, a Dependabot pull request or a fork; the agent cannot
  trigger them.

**Result:** not run yet.

## Before the merge

- [ ] **376 — The moved tests in `tests.yml`.** The pull request's run of *tests*. **Expected:** `changes` sets
  `metadata-comparison`, `metadata-push`, `verification-canary` and `build-system-change` to `true` (the pull request
  changes `tests.yml`); the four jobs run their scripts and pass, each with its "All tests … passed." line; `tests`
  lists each job with `success` and passes. The pull request has no run of the workflow `verification-metadata`.
  **Result:**
- [ ] **377 — A pull request with a build-system change: the strict mode.** The pull request's run of *build-apk*;
  this change modifies `docs/scripts/update-verification-metadata.sh`, so it has a build-system change. **Expected:**
  *Find build-system changes* logs, among others, `build-system change: docs/scripts/update-verification-metadata.sh`
  and `build-system change: docs/scripts/compare-verification-metadata.sh`, then `build-system-changed=true` and
  `mode=strict`; *Verification canary* passes; *Compare the verification metadata
  with the base* logs "Comparing with docs/scripts/compare-verification-metadata.sh of the base commit ‹sha›." with
  the SHA of the base commit, then "gradle/verification-metadata.xml is unchanged against the base."; *Build every task set
  strictly* logs five Gradle calls without `--write-verification-metadata`, the last one `resolveAapt2AllOs`, and
  "All five task sets passed in strict mode. …"; *Prepare the debug keystore* and *Build, test and lint* are skipped.
  The run has `keltkey-dev-logging-unsigned`, `keltkey-dev-nolog-unsigned`, `reports`, `keltkey-dev-logging-apk`,
  `keltkey-dev-nolog-apk` and `keltkey-dev-apks`, and no `verification-metadata`; `build-nolog` and *push verification
  metadata* are skipped. `sign` and `sign-nolog` each log "Signing certificate SHA-256 (Play Console format):
  19:DB:C6:2D:88:8A:C7:A2:FE:DD:DF:D7:9B:5E:78:BC:89:79:03:E2:E6:C5:A8:4D:AB:2D:5D:44:7E:07:78:6A". Record the
  durations of `build` and of the step *Build every task set strictly*. **Result:**
- [ ] **378 — A pull request without a build-system change: the normal mode.** A throwaway branch from this change's
  branch that changes only one line of `ROADMAP.md`, and a pull request from it into this change's branch, so that its own diff holds only that line.
  **Expected:** *Find
  build-system changes* logs `build-system-changed=false` and `mode=normal`; *Build, test and lint* runs; the compare
  steps, *Build every task set strictly* and *Regenerate the verification metadata* are skipped; the run uploads
  `keltkey-dev-logging-unsigned`, `reports` and `keltkey-dev-logging-apk`; `sign-nolog`, `combine` and *push
  verification metadata* are skipped. Record the duration of `build`. Close the pull request and delete the branch.
  **Result:**
- [ ] **379 — A changed checksum is refused.** A throwaway branch from this change's branch that changes one hex digit
  of the `sha256 value` of the `.aar` of `androidx.core:core` in `gradle/verification-metadata.xml`, and a pull
  request from it into this change's branch. **Expected:** `mode=strict`; *Compare the verification metadata with the base* fails
  with "gradle/verification-metadata.xml was refused against the base (reasons: 1)." and its summary lists `refused:
  changed checksum androidx.core:core:‹version› core-‹version›.aar`; *Build every task set strictly* and every later
  step are skipped; `build` fails, so the run fails; the run has no artifact at all; `sign`, `sign-nolog`, `combine`
  and *push verification metadata* are skipped. Close the pull request and delete the branch. **Result:**

## After the merge

- [ ] **380 — The merge's push to `main`.** The run of *build-apk* for the merge. **Expected:** `mode=normal` with
  "Not a pull request: the normal build …"; `build` and `build-nolog` build as before, with no strict or write run;
  `sign`, `sign-nolog` and `combine` pass and upload their artifacts. **Result:**
- [ ] **381 — A Dependabot Gradle pull request, end to end.** On a Dependabot pull request that changes
  `gradle/libs.versions.toml`. **Expected:** in *build-apk*, `mode=write`; *Regenerate the verification metadata*
  passes; *Compare the regenerated verification metadata with the base* reports the new checksums; the run has the
  artifact `verification-metadata` and no APK and no `reports`; *Merge the deps-verify pull request instead* fails
  `build` with the error naming `deps-verify/dependabot/…` and ending "If this branch was edited by hand, comment
  @dependabot recreate."; `sign` is skipped. *push verification metadata* runs
  although `build` failed, passes, and its summary names the branch and the link "Open a pull request"; the branch
  has one new commit by `github-actions[bot]` whose parent is Dependabot's head commit and which changes only
  `gradle/verification-metadata.xml`. Open the pull request with the link: its *build-apk* run has `mode=strict`, the
  comparison reports the added checksums, the strict runs pass, and `sign` and `sign-nolog` sign both APKs. Keep it
  open for 382. If *push verification metadata* is skipped, stop and ask the maintainer (design §13, F1).
  **Result:**
- [ ] **382 — Dependabot updates its branch.** With the pull request of 381 open, comment `@dependabot rebase` on
  Dependabot's pull request. **Expected:** the new run is again `mode=write` and fails `build` with the same error;
  *push verification metadata* adds one commit to the deps-verify branch with the previous tip and Dependabot's new
  head commit as parents, without a force-push (or recreates the branch, with the recreation text in its summary, when
  `main`'s workflow files changed). Merge the deps-verify pull request; Dependabot then closes its own pull request
  (or close it by hand). **Result:**
- [ ] **383 — A Dependabot `github-actions` pull request.** On a Dependabot pull request that changes only action
  pins. **Expected:** `mode=normal` (no build-system change); the run builds as for any pull request without a
  build-system change; *push verification metadata* is skipped. **Result:**
- [ ] **384 — A fork pull request with a build-system change.** Only once the repository is public, or with a fork
  while it is private: a pull request from a fork that changes `gradle.properties` harmlessly (for example a comment).
  **Expected:** after *Approve workflows to run* (if asked), `mode=strict`; the comparison is unchanged and the strict
  runs pass key-less; the run uploads `reports` and no APK; `sign`, `sign-nolog`, `combine` and *push verification
  metadata* are skipped. **Result:**
