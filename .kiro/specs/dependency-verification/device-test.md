# Dependency verification and repository filtering: manual checklist

Checks of the dependency verification, the two CI jobs and the secret handling ([design](design.md)). They are
`TESTS.md` checks **336–347**. None needs a phone: they run on the maintainer's Mac and on GitHub (Dependabot pull
requests, workflow runs, repository settings).

- **Before the merge, 336–338:** on the Mac, on this change's branch (or a local branch made from it). They need
  neither GitHub nor `main`, and they must pass before the merge, because strict verification on `main` would block
  an Android Studio that resolves something the generation missed.
- **After the merge, 339–347:** they need this change on `main`, because Dependabot opens its pull requests against
  `main` and the workflow file of a pull request run comes from it.

**Result:** not run yet.

**Prerequisites.**

- For 336–338: the Mac with the environment of `keltkey-build-env.md` adapted to macOS, and Android Studio.
- For 339–341 and 344: a Dependabot pull request. If none is open, *Insights › Dependency graph › Dependabot ›
  Check for updates* (or wait for the weekly run).
- For 342 and 343: a throwaway branch of this repository and a pull request from it, closed afterwards.

## Before the merge

- [ ] **336 — The local script on macOS.** On a local branch made from this change's branch, change one library
  version in `gradle/libs.versions.toml` and run `docs/scripts/update-verification-metadata.sh`. **Expected:** it
  finishes with `added …` lines and the review hint; `git diff` shows only new entries; for the build's aapt2 version
  the file lists the `-linux.jar`, `-osx.jar` and `-windows.jar`; a second run prints
  "gradle/verification-metadata.xml is unchanged.". Discard the branch. **Result:**
- [ ] **337 — Android Studio with strict verification.** On this change's branch, open the project in Android Studio
  and sync, then open a library class (for example from `androidx.core`) and choose *Download Sources*, then run
  *Phone, with logging* or an *Emulator* run configuration. **Expected:** the sync passes without a verification
  error, the run configuration builds and installs, and the sources download works. **If the sync or the build fails
  with "Dependency verification failed":** Gradle's report under `build/reports/dependency-verification/` names the
  missing artifacts. Find the Gradle task that resolves them, add it to design §5.1 step 4.2 (the generation covers
  every configuration the builds use, M4), regenerate with the script, commit, and run 336 and 337 again before the
  merge. **Result:**
- [ ] **338 — Refusals in the local script and strict mode on the Mac.** On a local branch made from this change's
  branch:
  - (a) add `<trust group=".*" regex="true"/>` to `<trusted-artifacts>` in `gradle/verification-metadata.xml` and
    run the script. **Expected:** it prints `refused: the configuration of OLD is not the allowed one` and `refused:
    the configuration of NEW is not the allowed one`, exits 1, leaves the file as it was before the run (with the
    added rule) and keeps the generated one as `build/verification-metadata/refused.xml`.
  - (b) undo (a), change the line in `gradle.properties` to `org.gradle.dependency.verification=lenient` and run the
    script. **Expected:** its first Gradle call fails at `settings.gradle.kts` with "Dependency verification must be
    strict (dependency-verification M1), but this build runs with --dependency-verification=lenient. …", before
    `buildSrc` is built; the script prints "Generation failed; gradle/verification-metadata.xml is unchanged." and
    exits non-zero; `git status` shows only the change to `gradle.properties`.
  - (c) undo (b), add the line `org.gradle.dependency.verification=lenient` to `~/.gradle/gradle.properties` on the
    Mac and sync the project in Android Studio. **Expected:** the sync fails with the same message. Remove the line
    and sync again: the sync passes.

  Discard the branch. **Result:**

## After the merge

- [ ] **339 — A Dependabot Gradle pull request, end to end.** On a Dependabot pull request that changes
  `gradle/libs.versions.toml`, look at the checks. **Expected:** *build* fails with Gradle's "Dependency verification
  failed"; its step *Verification canary* before that passes with the notice "The verification canary passed: Gradle
  refused a wrong checksum of the Android Gradle plugin."; *verification metadata* passes with a warning, its
  summary lists the new checksums and the diff, and the run has the artifact `verification-metadata`; *push
  verification metadata* passes, and its summary names the branch
  `deps-verify/dependabot/…` and the link "Open a pull request". The branch has one new commit, by
  `github-actions[bot]`, whose parent is Dependabot's head commit and which changes only
  `gradle/verification-metadata.xml`. Open the pull request with the link: its CI runs without an approval step,
  *build* passes with the dev key and uploads `keltkey-dev-logging-apk`, and *verification metadata* reports the file
  as current. Keep the pull request open for 340. **Result:**
- [ ] **340 — Dependabot updates its branch.** With the pull request of 339 still open:
  - (a) make sure no change to `.github/workflows/` reached `main` since Dependabot's last rebase, then comment
    `@dependabot rebase` on Dependabot's pull request. **Expected:** *push verification metadata* runs again and adds
    one commit to the deps-verify branch with two parents (the previous tip and Dependabot's new head commit); nothing
    was force-pushed (the branch's previous tip is an ancestor of the new one). The open pull request shows the new
    commit, and its new CI run waits for *Approve workflows to run*; after the approval it passes. Record
    `HAS_DEV_KEY` of the approved run (in the *build* job's environment in the log); either value is acceptable, since
    true results from a deliberate human action, as in M16.
  - (b) merge a change to `.github/workflows/` into `main` (for example a Dependabot `github-actions` pull request),
    then comment `@dependabot rebase` again. **Expected:** *push verification metadata* passes; its summary says that
    `deps-verify/…` was deleted and pushed anew because `main`'s workflow files changed, and to open a new pull
    request. The pull request opened in 339 is closed. The branch now has one commit by `github-actions[bot]`, whose
    parent is Dependabot's new head commit and which changes only `gradle/verification-metadata.xml`. Open a new pull
    request with the link; its CI runs without an approval step and passes. If GitHub refuses the push, the job
    fails with git's message: record it and stop (design §11, F6).

  Merge the open deps-verify pull request. Dependabot then closes its own pull request (or close it by hand).
  **Result:**
- [ ] **341 — A Dependabot `github-actions` pull request.** On a Dependabot pull request that only changes action
  pins. **Expected:** *verification metadata* reports "verification-metadata.xml is current." without an artifact;
  *push verification metadata* is skipped; *build* builds key-less, uploads the reports and no APK. **Result:**
- [ ] **342 — A changed checksum is refused.** On a throwaway branch, change one hex digit of the `sha256 value` of the
  `.aar` of `androidx.core:core`, which `androidx.core:core-ktx` pulls in (or the jar or `.aar` of a library in
  `gradle/libs.versions.toml`; not an aapt2 jar and not a
  POM of an unused version) in `gradle/verification-metadata.xml` and open a pull request. **Expected:** *build* fails with "Dependency verification
  failed" and the reports artifact holds `build/reports/dependency-verification/`; *verification metadata* fails with
  "The generated verification-metadata.xml was refused", its summary names the entry (`refused: changed checksum
  G:N:V F (Gradle added also-trust)`), and the artifact is still uploaded.
  **Result:**
- [ ] **343 — A trust rule and lenient mode are refused in CI.** On the throwaway branch of 342, with its change
  undone:
  - (a) add `<trust group=".*" regex="true"/>` to `<trusted-artifacts>` and push. **Expected:** *verification
    metadata* fails; its summary lists `refused: the configuration of OLD is not the allowed one` and `refused: the
    configuration of NEW is not the allowed one`. *build* fails in the step *Verification canary* with "The
    verification canary failed: a build with a wrong checksum of the Android Gradle plugin passed, so Gradle does not
    verify dependencies.", because the rule trusts the plugin's jar in the canary's copy too (or with "failed for
    another reason" if the copy's build stops for another reason first).
  - (b) undo (a), set `org.gradle.dependency.verification=lenient` in `gradle.properties` and push. **Expected:**
    *build* fails in the step *Verification canary* with "the build with a wrong checksum failed for another
    reason", and its log shows Gradle's "Dependency verification must be strict (dependency-verification M1), but
    this build runs with --dependency-verification=lenient. …"; *verification metadata* fails in *Regenerate the
    verification metadata* with the same Gradle message, and the run has no artifact `verification-metadata`.

  Close the pull request and delete the branch. **Result:**
- [ ] **344 — Who gets the dev key.** On a Dependabot pull request: open the *build* job of the run Dependabot
  triggered, then select *Update branch* on the pull request, then re-run Dependabot's original run. **Expected:**
  Dependabot's run and its re-run have `HAS_DEV_KEY` false (in the job's environment in the log), prepare the debug
  keystore and upload no APK; the run after *Update branch*, triggered by the maintainer, has `HAS_DEV_KEY` true,
  passes *Check the configuration* and uploads `keltkey-dev-logging-apk` (accepted, M16). Dependabot stops rebasing
  a branch someone else pushed to; afterwards comment `@dependabot recreate`. **Result:**
- [ ] **345 — A pull request from a fork.** Only once the repository is public, or with a fork while it is private:
  open a pull request from a fork. **Expected:** after *Approve workflows to run* (if asked), *build* has
  `HAS_DEV_KEY` false, builds key-less and uploads no APK; *verification metadata* runs; *push verification metadata*
  is skipped. A re-run of the run gives the same. **Result:**
- [ ] **346 — Repository settings.** **Expected:** *Settings › Secrets and variables › Dependabot* has no secret;
  *Settings › Actions › General* has *Allow GitHub Actions to create and approve pull requests* off and, while the
  repository is private, *Send write tokens to workflows from pull requests* and *Send secrets to workflows from pull
  requests* off. **Result:**
- [ ] **347 — Cooldown (optional).** On the next weekly Dependabot pull request, compare each proposed version's
  release date with the date of the pull request. **Expected:** no proposed version is younger than 7 days, unless the
  pull request is a security update. **Result:**
