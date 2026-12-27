# Requirements: check-play-signing, a check of the Google Cloud setup of the Play upload signing

Related: [design](design.md) ("M*n*", "T*n*") · [tasks](tasks.md) · [spec conventions](../../steering/keltkey-specs.md) · [workflow rules](../../steering/keltkey-workflows.md) · [docs rules](../../steering/keltkey-docs.md) · [cloud-hsm-signing design](../cloud-hsm-signing/design.md)

## Summary

The Google Cloud setup of the Play upload signing (the HSM key, the Workload Identity pool and its provider, the
signing role, the audit configuration, the state bucket) has so far been checked only by hand, with `gcloud`
(checks 444, 449 and 450 of `TESTS.md`).

After this change a workflow `check-play-signing.yml`, started by hand on `main`, checks it without any secret and
without any right to sign or change anything. It exchanges GitHub's OIDC token through a Workload Identity pool of
its own, `github-check`, whose only principal has a read-only custom role. It runs `tofu plan` against the state in
the bucket and fails when changes are pending. In addition, it asserts through Google's REST APIs what `plan`
cannot see: the key's versions, the exact IAM policies of the key ring, the key and the project, the absence of
service accounts, the providers of each pool and the keys of the key ring. A failure is a failed run with the
reasons in the job summary.

The signing pool is renamed from `github` to `play-signing`, so that the signing pool and the check pool are easy
to tell apart, and the signing environment from `google-play` to `play-signing`. The signing provider's attribute
mapping and the signing role stay as they are, and its condition changes only in the environment's name. The
changeover keeps a signing path working, and at no time can a provider other than the old or the new signing
provider sign; the check provider never can.

The maintainer's decisions are M1–M15 in the [design's decision log](design.md#0-decision-log), with the strength
given there. Everything else is a proposal (T1–T8, T10–T12). No point is left open.

**Terms.**
- *The configuration*: `infra/play-signing/`.
- *The signing pool / provider*: the pool `play-signing` and its provider `github-actions`, used by the job `sign`
  of `prepare-play-hsm.yml`.
- *The signing environment*: the GitHub environment `play-signing` of the job `sign`; *the old environment*:
  `google-play`, which it replaces.
- *The old pool*: the pool `github` with its provider `github-actions`, which the signing pool replaces.
- *The check pool / provider*: the pool `github-check` and its provider `github-actions`, used only by the check.
- *The check*: the job `check` of `.github/workflows/check-play-signing.yml`.
- *The changeover*: the maintainer's steps from the first `apply` of this change to the first passing check
  (design §9).

## Requirement 1: The workflow

1. (M1, SHOULD) A workflow `.github/workflows/check-play-signing.yml` checks that the Google Cloud setup of the Play
   upload signing is as the configuration and `TECHNICAL.md` describe. It uses only the job's own GitHub OIDC
   token: no service account, no key, no secret.
2. (M6, MAY) It is started by hand only (`workflow_dispatch`, no inputs); no schedule, no push trigger.
3. (M7, MAY) Its job runs in no environment.
4. (M10, MAY) Every failed check fails the run, with the reasons in the job summary. Nothing else is notified.
5. (M5, MAY) The log and the summary show the values the check needs (project id and number, pool and provider
   names, key ring and key) unmasked, and nothing more; in particular no e-mail address of a person and no token.
6. *Proposal (T1):* the job follows the workflow rules: `permissions: {}` at the top, the job only `contents: read`
   and `id-token: write`, every `uses:` pinned to a full commit SHA, no `${{` inside `run:`, `timeout-minutes` set.
7. *Proposal (T7):* the plan's diff stays out of the log; the log and the summary list the pending changes by
   address and action (design §5.3).

## Requirement 2: The identity of the check

1. (M7, MAY) The check has its own pool `github-check` with exactly one provider. Its attribute condition admits
   only the repository id and `job_workflow_ref` equal to
   `‹owner›/‹name›/.github/workflows/check-play-signing.yml@refs/heads/main`.
2. (M7, MAY) The check's read-only role is bound to a principal of the check pool only.
3. (M3, MUST NOT) The check's identity has no right to sign and no right to change anything: its role holds no
   `cloudkms.cryptoKeyVersions.useToSign` and no write permission, and the check never runs `apply`.
4. *Proposal (T3):* the role holds exactly the read permissions of the explicit list of design §4.3, and the state
   is read with `-lock=false`. Every permission of the role is a read permission from that list; a permission is
   added to the list only with what needs it. A read permission is one that Google's REST reference requires only
   for methods that return data and that allows neither `cloudkms.cryptoKeyVersions.useToSign` nor any change.

## Requirement 3: The plan

1. (M2, MAY) The check runs OpenTofu in plan mode against the state in the bucket and passes this part only when no
   changes are pending. It never applies.
2. (M13, MUST) The check can read the state object; its role allows it, and the plan runs with `-lock=false`
   (M2, MAY).
3. *Proposal (T5):* the configuration's input values come from the repository variables and the run's repository
   (design §5.2); a variable that does not match the configuration shows as a pending change.

## Requirement 4: The assertions

1. (M4, MAY) In addition to the plan, the check asserts through Google Cloud's REST APIs:
   1. the key: protection level HSM, exactly one enabled version, not imported (other versions may exist when they
      are disabled, scheduled for destruction or destroyed, design §6.1);
   2. the key ring's policy is exactly the one signing binding;
   3. the key's own policy is empty;
   4. the project's policy grants roles only to the owner, to Google's service agents and (M7) to the check's
      principal, and holds the Cloud KMS audit configuration;
   5. the project has no service account;
   6. each of the two pools holds exactly its one expected provider, with the expected attribute condition and
      attribute mapping;
   7. the key ring holds exactly the one key.
2. *Proposal (T6):* the check also asserts, with `testIamPermissions`, that its own identity holds none of a list of
   signing and write permissions (design §6.9).
3. *Proposal (T6):* each assertion runs even when another one or the plan failed, so one run lists every reason.
4. *Proposal (T6):* a service agent in the project's policy is recognized by its exact address and role (design
   §6.4), never by a pattern another project could match.
5. *Proposal (T6):* each REST call uses the HTTP method of Google's REST reference (design §6); in particular Cloud
   KMS `getIamPolicy` is a `GET`.

## Requirement 5: The signing pool and the signing environment

1. (M8, MAY) The signing pool is `play-signing` instead of `github`. The signing provider's attribute mapping and
   the signing role stay as they are; its condition changes only in the environment's name (R5.4). The repository variable `PLAY_UPLOAD_HSM_PROVIDER` keeps its name;
   its value becomes the new provider's name.
2. (M9, MUST) The changeover keeps signing working and leaves no window in which a second provider can sign: at
   every step only the signing providers (the old one, with `google-play`, until its removal; the new one, with
   `play-signing`, from its creation) can sign, and the check provider never. The old pool's id `github` is not
   used again.
3. (M15, MAY) The changeover is design §9, in this order, after the first release with the HSM key (check 452):
   create the environment `play-signing`; the targeted create-only `apply` from the branch; the trial signing run
   on a branch `diagnostic/‹topic›` created from the pull request's branch, with `PLAY_UPLOAD_HSM_PROVIDER` naming
   the new provider; the merge right after it (between the variable and the merge no release on `main` is
   possible, and the spec says so); after the merge the full `apply` that only removes the old pool, its provider
   and its binding; deleting the environment `google-play`; starting the check.
4. (M14, MAY) The signing environment is `play-signing` instead of `google-play`, with the same protection rules;
   the job `sign` of `prepare-play-hsm.yml` names it, and the signing provider admits only it. The maintainer
   creates `play-signing` and deletes `google-play`; the agent does neither. The documentation and the assertions
   name `play-signing`; `TESTS.md` and the merged specs keep `google-play`.

## Requirement 6: Forks and the order of changes

1. (M11, MAY) The check is optional for a fork, and documented as such. A fork that never starts it has nothing to
   do.
2. (M12, MAY) A change of the configuration is applied from its branch before the merge; the check is started by
   hand after the merge. For this change, the `apply` that removes the old pool follows the merge (M15).
   `TECHNICAL.md` and the pull request body give this order.

## Requirement 7: Documentation and tests

1. *Proposal (T10):* `TECHNICAL.md` describes the check and the second pool; `TECHNICAL.md` and `FORKING.md` name
   the environment `play-signing`; `FORKING.md` names the check as optional; `TESTS.md` gets checks 464–470; the *Specs* table gets a row.
2. *Proposal (T8):* the check's script and its test lie in `.github/workflows/check-play-signing/`; the test runs in
   a job of `tests.yml` when they or `infra/play-signing/main.tf` change.

## Kept decisions of earlier specs

1. (cloud-hsm-signing M1, M3, M4, M29, MUST, kept; M3 with the environment `play-signing`, M14) Only the job `sign`
   of `prepare-play-hsm.yml`, in `play-signing`
   after the approval, can sign; the key is HSM and not exportable; every signature is logged. The check weakens
   none of them. cloud-hsm-signing M3 holds for every principal that can use the key: Google Cloud also accepts
   the check provider's tokens, without the environment `play-signing`, but their principal holds only
   `playSigningChecker`, which can neither sign with the key nor change it (design §0).
2. (cloud-hsm-signing M10, M32, kept) The configuration stays plain HCL for OpenTofu and Terraform; its `import`
   blocks and the bootstrap stay as they are.
3. In `prepare-play-hsm.yml` only the environment's name changes (M14); `.github/actions/sign-bundle-hsm/` does not
   change; `sign` stays the only job of
   `prepare-play-hsm.yml` with `id-token: write`. The job `check` has it too (M7, which overrules cloud-hsm-signing
   M18 as far as `sign` was the only such job of the repository).
4. (prepare-play M3, play-release-build M6, MUST, kept for `play-signing`, M14) The environment `play-signing` has
   the deployment branches `main` and `diagnostic/*` and the required reviewer `keltkey-maintainers`, and the job
   `sign` of `prepare-play-hsm.yml` is the only job that names it (design §0, §12).

## Acceptance criteria

1. `python3 .github/workflows/check-play-signing/check-test.py` passes and covers the cases of design §10.1.
2. In `infra/play-signing/`, `tofu fmt -check -recursive` and, after `tofu init -backend=false
   -lockfile=readonly`, `tofu validate` pass with OpenTofu 1.13.13; the lock file is unchanged.
3. `main.tf` has the resources of design §4.2 and no others; the role `playSigningChecker` has exactly the
   permissions of design §4.3, the 19 read permissions of its explicit list, and none is
   `cloudkms.cryptoKeyVersions.useToSign`.
4. `check-play-signing.yml` parses as YAML; its `on:` is only `workflow_dispatch`, without `inputs`; it has
   `permissions: {}` at the top, one job with exactly `contents: read` and `id-token: write`, no `environment:`, no
   `secrets.`, every `uses:` pinned to a 40-character SHA, no `${{` inside a `run:`, `timeout-minutes` set; no `run:`
   of it calls `tofu`, and it has no `workflow_call` trigger. `check.py` calls `tofu` only with the
   subcommands `init`, `plan` and `show`, and `plan` always with `-lock=false` (shown by the test, design §10.1).
5. `actionlint`, if available, reports nothing on `check-play-signing.yml` and `tests.yml`.
6. `tests.yml` and `changes.sh` have the job and block of design §10.3, and `changes.sh` run locally on a diff that
   touches only `.github/workflows/check-play-signing/check.py` prints `check-play-signing=true` and every other
   output `false`.
7. `git diff --stat main...` lists only the files of design §2; `.github/actions/` and every merged spec are
   unchanged; `git diff main... -- .github/workflows/prepare-play-hsm.yml` changes only `environment: play-signing`
   and comment lines; `git grep -nP '(?<!procedure-)google-play' -- ':!TESTS.md' ':!.kiro/specs/'` prints
   nothing (the anchor `#release-procedure-google-play` names a section and stays).
8. The lines that `git diff main... -- TESTS.md` adds contain no `actions/runs/`, no `run #` and no number of ten or
   more digits; checks 464–470 exist, 464–466 as ✅, 467 as ◩ with the first run's result and 468–470 as ⬜, as
   design §8 says, and the Summary lists each of them accordingly.
9. `TECHNICAL.md` gives the defaults `pool_id` (`play-signing`), `check_pool_id` (`github-check`) and
   `check_provider_id` (`github-actions`) and names no pool `github`; the lines that `git diff main... --
   TECHNICAL.md FORKING.md infra .github` adds contain none of the words "changeover", "old pool", "renamed",
   "formerly", "no longer".
10. `git grep -nE 'FIND-[0-9]+|threat.?model'` prints nothing.
11. The other tests of `tests.yml` pass locally where their tool is installed, and the Gradle gate passes:
    `export ANDROID_HOME=/projects/sandbox/.android-sdk ANDROID_USER_HOME=/projects/sandbox/.android GRADLE_USER_HOME=/projects/sandbox/.gradle; unset APPLICATION_ID; ./gradlew --no-daemon assembleDev testDevDebugUnitTest lintDevDebug`.
12. The pull request body lists the maintainer's steps of design §9 in order and checks 464–470.
13. After the merge, the maintainer's checks 464–470 pass (design §11).

## Out of scope

- Google Play: no Play Console and no Play Developer API check.
- Notifications on a failed check, and any automatic start.
- Reading audit log entries (the `AsymmetricSign` entries of check 449).
- Changing GitHub settings or variables, running `apply` or starting a run against Google Cloud; these are the
  maintainer's steps (design §9).
