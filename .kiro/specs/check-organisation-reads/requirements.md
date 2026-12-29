# Requirements: check-organisation-reads, the check of the Play signing setup also reads the organisation

Related: [design](design.md) ("M*n*", "T*n*", "§*n*") · [spec conventions](../../steering/keltkey-specs.md) · [workflow rules](../../steering/keltkey-workflows.md) · [docs rules](../../steering/keltkey-docs.md) · [check-play-signing](../check-play-signing/requirements.md) · [play-signing-organisation](../play-signing-organisation/requirements.md)

## Summary

`check-play-signing` reads only the project today. A right granted at the organisation reaches the key by
inheritance and leaves no trace in the project's policies or in alert C. After this change the check also reads
the organisation: its IAM policy against an allow-list, the two organisation policies against service-account
keys, and the content of its own organisation role; its own-rights row covers the organisation too. It also runs
once a week on a schedule.

The check's identity gets a second custom role, `playSigningOrganizationChecker`, at the organisation, created and
bound by the super admin by hand. `playSigningChecker` and the OpenTofu configuration do not change.

Maintainer decisions are M1–M11 of the [design's decision log](design.md#0-decision-log), with their strength;
everything else is a proposal (T1–T4). No point is open.

## Requirement 1: The organisation role

1. (M1, MAY) The check's identity (the principal set of the pool `github-check`) holds, besides
   `playSigningChecker` on the project, the custom role `playSigningOrganizationChecker` at the organisation and
   nothing else there. The super admin creates and binds it by hand; `infra/play-signing/` does not change, and
   `playSigningChecker` keeps its 24 permissions (M9).
2. (M3, MAY) The role holds exactly the reads the new rows need: the organisation's IAM policy, the effective
   organisation policies and the role's own definition (design §2), and no Cloud Asset permission.
3. (check-play-signing M3, MUST NOT, kept) The check's identity has no right to sign or to change anything, at the
   organisation either.

## Requirement 2: The new rows

1. (M4, MAY) **The organisation's IAM policy** passes only when every binding is on the allow-list:
   *Organization Administrator* for exactly one user account of the organisation's domain (the super admin), the
   reviewer's account with exactly its two roles, and the check's principal set with
   `playSigningOrganizationChecker`; no binding has a condition. Any other role or member fails the row: the
   domain's creator roles, a leftover temporary role, an extra holder, a custom role.
2. (M5, MAY) **The organisation policies** row passes only when `iam.disableServiceAccountKeyCreation` and
   `iam.disableServiceAccountKeyUpload` are both enforced for the project. The managed constraints are not checked
   by name.
3. (M8, MAY) **The check's own rights** also asserts that the check's identity holds none of a list of change
   permissions at the organisation, and that `playSigningOrganizationChecker` holds exactly its permissions.
4. (M2, MAY) Together with the existing rows this shows who can sign: nothing at the organisation (none of the
   allow-listed roles holds `cloudkms.cryptoKeyVersions.useToSign`), and in the project exactly the signing pool
   and the project's single owner. The expected owner comes from the project's policy, not from a secret or the
   code.
5. (M10, MAY) Without `PLAY_SIGNING_ORGANIZATION` the two new rows show "skipped, no organisation", the own-rights
   row's detail says the organisation was skipped, and the run does not fail. An organisation that cannot be read fails the row, and
   the reason names the missing permission where the call needs one.
6. (play-signing-organisation M25, MUST NOT, kept) No row, log line or summary shows an address of a person; the
   rows report counts and member types.

## Requirement 3: The weekly schedule

1. (M6, MAY) The workflow also runs every Saturday at 04:38 UTC, on `main`, without inputs.
2. (M7, MAY) A scheduled run in a repository where the check is not set up ends without failure and requests no
   token; a run started by hand fails there as today.
3. (M10, MAY) A failed scheduled run is reported by GitHub's own mail to the account that last changed the `cron`
   line or last enabled the workflow, which after this change is the agent account; no new permission, secret or
   notification.

## Requirement 4: Documentation and tests

1. *Proposal (T4):* `TECHNICAL.md` describes the second role, the super admin's steps, the new rows and their
   failures, the schedule with its 60-day rule and who receives its failure mail, and only the current state. (M10,
   MAY) It may describe how the maintainer makes the mail go to his own account.
2. `check-test.py` covers every new row, the skipped case and the workflow file (design §6).
3. (M11, MAY) A change of `.github/workflows/check-play-signing.yml` alone also runs `check-test.py` in `tests.yml`.
4. *Proposal (T4):* `TESTS.md` gets checks 490–492 (design §8), without run links, run ids or run numbers.

## Acceptance criteria

1. `python3 .github/workflows/check-play-signing/check-test.py` passes and covers the cases of design §6.
2. `check.py` has 14 rows, the two new ones named as in design §3; with `PLAY_SIGNING_ORGANIZATION` unset the test
   shows both and the organisation part of the own-rights row as skipped and the run passing.
3. `check-play-signing.yml`'s `on:` holds exactly `workflow_dispatch` (no inputs) and `schedule` with the one cron
   `38 4 * * 6`; the other properties of check-play-signing's acceptance criterion 4, as play-signing-organisation's
   acceptance criterion 5 amends it (the two secrets only as the `TF_VAR_…` entries of *Check the Google Cloud
   setup*), still hold; the job's only new key is the `if:` of design §5; `actionlint`, if available, reports
   nothing.
4. `git diff --stat main...` changes no file under `infra/`, `.github/actions/` or a merged spec, and under
   `.github/workflows/tests/` only `changes.sh`.
5. `TECHNICAL.md` lists the three permissions of `playSigningOrganizationChecker` and the super admin's steps of
   design §4 with placeholders only, the schedule as design §7 says, and *What the log shows* names the organisation's policy and the exposure of
   design §7; neither `TECHNICAL.md` nor the workflow's
   comments say that the check runs by hand only, that nothing else is notified, or that `playSigningChecker` is
   the check's only role; wherever they name the check's rights, they name both roles.
6. The lines that `git diff main...` adds contain no real address of the organisation and not the alert address
   (M25); `TESTS.md`'s added lines hold no `actions/runs/`, no `run #` and no number of ten or more digits.
7. `tests/changes.sh` prints `check-play-signing=true` for a diff that touches only `check-play-signing.yml`, and
   otherwise the same outputs as on `main`.
8. The pull request body lists the maintainer's steps (design §4, then checks 490–492).

## Out of scope

Cloud Asset Inventory and Policy Analyzer; the billing account; the organisation's audit configuration and its
Admin Activity log; groups; folders; any change of `playSigningChecker` or of the reviewer account's roles.
