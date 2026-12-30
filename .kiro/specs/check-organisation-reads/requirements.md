# Requirements: check-organisation-reads, the check of the Play signing setup also reads the organisation

Related: [design](design.md) ("M*n*", "T*n*", "§*n*") · [spec conventions](../../steering/keltkey-specs.md) · [workflow rules](../../steering/keltkey-workflows.md) · [docs rules](../../steering/keltkey-docs.md) · [check-play-signing](../check-play-signing/requirements.md) · [play-signing-organisation](../play-signing-organisation/requirements.md)

## Summary

`check-play-signing` reads only the project today. A right granted at the organisation reaches the key by
inheritance and leaves no trace in the project's policies or in alert C. After this change the check also reads
the organisation: its IAM policy against an allow-list, the two organisation policies against service-account
keys, and the content of its own organisation role. It also runs once a week on a schedule.

Google's Organizations API does not accept a federated token, so the check's identity becomes a key-less service
account, `play-signing-checker`, that only the pool `github-check` can impersonate. It holds `playSigningChecker`
on the project (OpenTofu) and a second custom role, `playSigningOrganizationChecker`, at the organisation, which
the super admin creates and binds by hand.

Maintainer decisions are M1–M13 of the [design's decision log](design.md#0-decision-log), with their strength;
everything else is a proposal (T1–T6). No point is open.

## Requirement 1: The check's identity and its roles

1. (M12, MAY) All of the check's reads, `tofu plan` included, run as the key-less service account
   `play-signing-checker` of the project, managed by OpenTofu. Only the pool `github-check`'s principal set can
   impersonate it; that principal set holds no role in the project.
2. (M1, M12, MAY) The service account holds `playSigningChecker` on the project, with its 24 permissions unchanged
   (M9), and `playSigningOrganizationChecker` at the organisation and nothing else there. The super admin creates
   the organisation role and binds it to the service account by hand.
3. (M3, MAY) The organisation role holds exactly the reads the new rows need: the organisation's IAM policy, the
   effective organisation policies and the role's own definition (design §2), and no Cloud Asset permission.
4. (check-play-signing M3, MUST NOT, kept) The check's identity has no right to sign or to change anything, at the
   organisation either.

## Requirement 2: The rows

1. (M4, MAY) **The organisation's IAM policy** passes only when every binding is on the allow-list:
   *Organization Administrator* for exactly one user account of the organisation's domain (the super admin), the
   reviewer's account with exactly its two roles, and the check's service account with
   `playSigningOrganizationChecker`; no binding has a condition. Any other role or member fails the row: the
   domain's creator roles, a leftover temporary role, an extra holder, a custom role.
2. (M5, MAY) **The organisation policies** row passes only when `iam.disableServiceAccountKeyCreation` and
   `iam.disableServiceAccountKeyUpload` are both enforced for the project. The managed constraints are not checked
   by name.
3. (M8, M13, MAY) **The check's own rights** asserts that `playSigningOrganizationChecker` holds exactly its three
   permissions; with the allow-list this shows that the check's identity holds no right to change at the
   organisation. It does not call `testIamPermissions` on the organisation.
4. *Proposal (T5):* the project's rows cover the new account: the project's policy grants `playSigningChecker` to
   the check's service account and nothing to the pool's principal set; the project has exactly the reviewer's and
   the check's service accounts, both enabled and without a user-managed key; only the pool's principal set may
   impersonate the check's account; the own-rights row also asks on the check's account.
5. (M2, MAY) Together these rows show who can sign: nothing at the organisation (none of the allow-listed roles
   holds `cloudkms.cryptoKeyVersions.useToSign`), and in the project exactly the signing pool and the project's
   single owner. The expected owner comes from the project's policy, not from a secret or the code.
6. (M10, MAY) Without `PLAY_SIGNING_ORGANIZATION` the two new rows show "skipped, no organisation", the own-rights
   row's detail says the organisation was skipped, and the run does not fail. An organisation that cannot be read
   fails the row, and the reason names the missing permission.
7. (play-signing-organisation M25, MUST NOT, kept) No row, log line or summary shows an address of a person; the
   rows report counts and member types.

## Requirement 3: The weekly schedule

1. (M6, MAY) The workflow also runs every Saturday at 04:38 UTC, on `main`, without inputs.
2. (M7, MAY) A scheduled run in a repository where the check is not set up ends without failure and requests no
   token; a run started by hand fails there as today.
3. (M10, MAY) A failed scheduled run is reported by GitHub's own mail to the account that last changed the `cron`
   line or last enabled the workflow, which after this change is the agent account; no new permission, secret or
   notification.

## Requirement 4: Documentation and tests

1. *Proposal (T4):* `TECHNICAL.md` describes the check's service account, the second role, the maintainer's steps,
   the new rows and their failures, the schedule with its 60-day rule and who receives its failure mail, and only
   the current state. (M10, MAY) It may describe how the maintainer makes the mail go to his own account.
2. `check-test.py` covers every new or changed row, the skipped case and the workflow file (design §6).
3. (M11, MAY) A change of `.github/workflows/check-play-signing.yml` alone also runs `check-test.py` in `tests.yml`.
4. *Proposal (T4):* `TESTS.md` gets checks 490–492 (design §8), without run links, run ids or run numbers.

## Acceptance criteria

1. `python3 .github/workflows/check-play-signing/check-test.py` passes and covers the cases of design §6.
2. `check.py` has 14 rows, named as in design §3; with `PLAY_SIGNING_ORGANIZATION` unset the test shows both new
   rows and the organisation part of the own-rights row as skipped and the run passing.
3. `check-play-signing.yml`'s `on:` holds exactly `workflow_dispatch` (no inputs) and `schedule` with the one cron
   `38 4 * * 6`; the token step impersonates the check's service account as design §5 says; the other properties of
   check-play-signing's acceptance criterion 4, as play-signing-organisation's acceptance criterion 5 amends it (the
   two secrets only as the `TF_VAR_…` entries of *Check the Google Cloud setup*), still hold; the job's only new
   key is the `if:` of design §5; `actionlint`, if available, reports nothing.
4. `git diff --stat main...` changes under `infra/` only `infra/play-signing/main.tf` and `outputs.tf`, nothing
   under `.github/actions/` or in a merged spec, and under `.github/workflows/tests/` only `changes.sh`;
   `tofu fmt -check` and `tofu validate` pass.
5. `TECHNICAL.md` lists the check's service account, the three permissions of `playSigningOrganizationChecker` and
   the maintainer's steps of design §4 with placeholders only, the schedule as design §7 says, and *What the log
   shows* names the organisation's policy and the exposure of design §7; neither `TECHNICAL.md` nor the workflow's
   or the configuration's comments say that the check runs by hand only, that nothing else is notified, that the
   check has no service account, that the reviewer's is the project's only service account, or that
   `playSigningChecker` is bound to the pool or is the check's only role; nor do the auth step's comment, the
   docstring of `check.py settings` or the detail of *The project's policy* describe the direct federation, a
   `settings` that writes only the summary and annotations, or `playSigningChecker` for the check pool.
6. The lines that `git diff main...` adds contain no real address of the organisation and not the alert address
   (M25); `TESTS.md`'s added lines hold no `actions/runs/`, no `run #` and no number of ten or more digits.
7. `tests/changes.sh` prints `check-play-signing=true` for a diff that touches only `check-play-signing.yml`, and
   otherwise the same outputs as on `main`.
8. The pull request body lists the maintainer's steps (design §4, then checks 490–492).

## Out of scope

Cloud Asset Inventory and Policy Analyzer; the billing account; the organisation's audit configuration and its
Admin Activity log; groups; folders; any change of `playSigningChecker`'s permissions or of the reviewer account's
roles.
