# Requirements: certificate-by-state, the upload certificate decided by the variable's state

Related: [design](design.md) · [tasks](tasks.md) · [spec conventions](../../steering/keltkey-specs.md) · [workflow rules](../../steering/keltkey-workflows.md) · [docs rules](../../steering/keltkey-docs.md)

## Summary

`prepare-play-hsm.yml` has a boolean input *certificate*. Ticked, only the job `sign` runs and creates the upload
certificate of the HSM key; it refuses when `PLAY_UPLOAD_HSM_CERTIFICATE` already holds the key's certificate.
Unticked, the run builds and signs, and `sign` fails when the variable is empty or holds another key's certificate.
So the maintainer has to tick the box according to the variable's state, which the run can see itself.

After this change the workflow has no input. The state of the repository variable `PLAY_UPLOAD_HSM_CERTIFICATE`
decides what a run does:

| State | What the run does |
|---|---|
| **empty** | Only `sign` runs. It creates the upload certificate of the HSM key, shows it in its summary with the reason and the fix (**set** the variable, in two cases), and fails. |
| **wrong content**: not one PEM certificate of an RSA 4096 key, or the certificate of another key | `version` and `build` run. `sign` signs nothing; it creates a new upload certificate of the HSM key, offers it in its summary with the reason (**wrong content**) and the fix (**replace** the variable, in two cases), and fails. |
| **correct**: the certificate of the HSM key | `version`, `build`, `sign` and `release-link` run as before. |

**Terms.**
- *The variable*: the repository variable `PLAY_UPLOAD_HSM_CERTIFICATE`.
- *Empty*: the variable's value is the empty string; an unset variable is empty (design §11 item 1).
- *Belongs to the HSM key*: the certificate's public key (its SubjectPublicKeyInfo) equals the public key of the HSM
  key's one enabled version, as Cloud KMS returns it.
- *A run that creates a certificate*: a run in the empty or the wrong-content state.

## Requirement 1: The workflow has no input

1. (M1, MAY) `prepare-play-hsm.yml` has no input *certificate* and no other input. *Run workflow* shows only the
   branch. prepare-play T5 ("The workflow has no input") applies again as written.
2. (M2, MAY) `version`, `build` and `release-link` run only when the variable is not empty, decided by a job-level
   `if:` on the variable. `version` changes in nothing else.
3. (M2, MAY) `sign` runs in every state: when the variable is empty, without `version` and `build`; otherwise after
   both succeeded. It runs in the environment `google-play` and only after the maintainer's approval, in every state.
4. (M2, MAY) Only `sign` decides between "wrong content" and "correct", because the comparison needs the HSM key's
   public key, which only `sign` can read.

## Requirement 2: The empty state

1. (M1, MAY) `sign` creates the upload certificate of the HSM key: subject `CN=‹DEVELOPER_NAME› upload key (Cloud
   HSM)`, valid 30 years (cloud-hsm-signing M26, kept). No bundle is built or signed, and there is no release link.
2. (M1, MAY) Its summary shows the reason "no upload certificate is set", the certificate's PEM and its SHA-256 in
   Play Console format.
3. (M8, MAY) The fix has the two cases of R3.3 with the verb **set** instead of "replace": (1) if a certificate of this
   key is already registered in Play, set the variable to exactly that certificate (the upload key certificate
   downloaded from Play Console), not to the offered one, because a new certificate needs an upload key reset; (2) if
   nothing is registered in Play yet, set it to the offered certificate, start the workflow again and upload that
   bundle: the first upload registers it. The message has no sentence on an upload key reset for an app with another
   upload key.
4. (M3, SHOULD) The run fails, so it cannot be mistaken for a release.

## Requirement 3: The wrong-content state

1. (M6, MAY) `sign` signs no bundle. It creates a new upload certificate of the HSM key, as in R2.1, and offers it in
   its summary; it does not change the variable.
2. (M5, MUST) The reason is **wrong content**, not an empty variable, and the fix tells to **replace** the variable,
   not to set it.
3. (M7, MAY) The fix has two cases: (1) if a certificate of this key is already registered in Play Console, replace
   the variable with exactly that certificate (the upload key certificate downloaded from Play Console), not with
   the offered one, because a new certificate needs an upload
   key reset; (2) if nothing is registered in Play yet, replace the variable with the offered certificate and
   register that in Play: start the workflow again, and the first upload registers it. The message has no sentence
   on an upload key reset for an app with another upload key.
4. (M6, MAY) The failure is loud: the run fails, its annotation states the reason and the fix, and the summary of
   `sign` starts with the reason.
5. (M6, MAY) The summary names what the variable holds: the SHA-256 of the other key's certificate, or that it is not
   one PEM certificate of an RSA 4096 key.
6. (M2, MAY) `version` and `build` have already run. Their run number is used up; nothing is uploaded.
7. (M3, SHOULD) The run fails.

## Requirement 4: The correct state

1. (M1, MAY) `version`, `build`, `sign` and `release-link` run as before this change: `sign` signs the bundle with
   the HSM key and checks it, and its summary and the release link are unchanged.
2. (cloud-hsm-signing M4, MUST, kept) `sign` signs with the HSM key and references no keystore secret.

## Requirement 5: No release without a bundle

1. (M4, SHOULD NOT) A run that creates a certificate offers a release. In such a run `release-link` does not run,
   and no artifact `keltkey-play-‹versionName›` exists.

## Requirement 6: Documentation and checks

1. (cloud-hsm-cleanup M9, MAY, kept) `TECHNICAL.md` and the code comments describe the three states as the current
   behaviour, with no reference to the input or to an earlier behaviour. `TECHNICAL.md` names no upload key reset
   (cloud-hsm-cleanup M8, MAY, kept).
2. (M9, MAY) In `TESTS.md`, checks 446 and 447 are withdrawn: they keep their numbers, texts and results, each gets a
   note that the input no longer exists, and the Summary lists them among the withdrawn checks.
3. (M9, MAY) New checks cover the three states: 457 the correct state, for upstream; 458 the empty and 459 the
   wrong-content state, both optional, each with a procedure that restores upstream's variable afterwards.
4. (steering `keltkey-docs`, kept; the steering states no strength) The `TESTS.md` entries this change adds or edits
   carry no link to a workflow run, no run id and no run number. `TECHNICAL.md`'s *Specs* table gets a row for
   `certificate-by-state`.

## Requirement 7: Kept decisions of earlier specs

1. (cloud-hsm-signing M3, MUST, kept) Of all GitHub jobs, only `sign`, in the environment `google-play` after the
   maintainer's approval, can obtain the credentials and sign. Its only permission is `id-token: write`; it is the
   only job with an environment and the only job with a `write` permission.
2. (cloud-hsm-signing M1, M29, MUST, kept) `infra/play-signing/` stays byte for byte unchanged: the key, the
   Workload Identity condition (workflow file `prepare-play-hsm.yml`, environment `google-play`, refs `main` and
   `diagnostic/*`) and the audit logs.
3. (prepare-play M5, MUST, kept) In the wrong-content and the correct state, the run fails before the build when its
   tag already exists. (In the empty state nothing is built and no tag is computed.)
4. (prepare-play M10, M12, M14, MUST, kept) `version.py` and its test do not change.
5. (prepare-play M4, MUST NOT, kept) The version is not an input of the run.

## Acceptance criteria

1. `type -P jarsigner keytool tar && node --test .github/actions/sign-bundle-hsm/sign-bundle-hsm.test.mjs` passes,
   with the cases of design §10.1.
2. `prepare-play-hsm.yml` parses as YAML; its `on:` is `workflow_dispatch` with no `inputs`, and
   `git grep -n 'inputs\.' -- .github/workflows/prepare-play-hsm.yml` prints nothing.
3. `git grep -n MODE -- .github/workflows/prepare-play-hsm.yml .github/actions/sign-bundle-hsm/` prints nothing.
4. The jobs' conditions in `prepare-play-hsm.yml` are exactly those of design §4.1.
5. `git grep -n -i -e 'certificate mode' -e 'certificate-mode' -e 'input \*certificate\*' -e '\*certificate\* off'
   -e 'tick \*certificate\*' -e 'input certificate' -- TECHNICAL.md FORKING.md .github` prints nothing.
6. `git grep -n -i 'upload key reset' -- TECHNICAL.md` prints nothing.
7. `git diff --stat main...` lists only the files of design §2.
8. In `prepare-play-hsm.yml`, `permissions: {}` is at the top; the only `write` is `id-token: write` in `sign`;
   `sign` is the only job with `environment:` (`google-play`); there is no `secrets.`; every `uses:` is pinned as
   before; no `run:` contains `${{`; every job has `timeout-minutes`.
9. In `TESTS.md`, the texts of 446 and 447 before their new notes are unchanged; the Summary lists 446 and 447 among
   the withdrawn checks and 457–459 among those not run; 457–459 exist as ⬜. The lines that `git diff main... --
   TESTS.md` adds contain no `actions/runs/`, no `run #` and no number of ten or more digits.
10. The other tests of `tests.yml` pass locally where their tool is installed (design §10.3), and `actionlint`, if
    available, reports nothing on `prepare-play-hsm.yml` apart from its known message on `$/.github/actions/…`.
11. The Gradle gate passes: `export ANDROID_HOME=/projects/sandbox/.android-sdk ANDROID_USER_HOME=/projects/sandbox/.android GRADLE_USER_HOME=/projects/sandbox/.gradle; unset APPLICATION_ID; ./gradlew --no-daemon assembleDev testDevDebugUnitTest lintDevDebug`.
12. `git grep -nE 'FIND-[0-9]+|threat.?model'` prints nothing.

## Out of scope

- Changing a GitHub variable or running the workflow against the HSM. These are the maintainer's checks 457–459.
- Any change to `infra/play-signing/`, to `version.py`, `check-bundle.sh` or their tests, to `tests.yml` and
  `changes.sh`, and to merged specs.
- Accepting the certificate in another format than PEM.
