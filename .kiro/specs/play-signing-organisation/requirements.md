# Requirements: play-signing-organisation, the Play signing project in its own Google Cloud organisation

Related: [design](design.md) ("M*n*", "T*n*", "§*n*") · [spec conventions](../../steering/keltkey-specs.md) · [workflow rules](../../steering/keltkey-workflows.md) · [docs rules](../../steering/keltkey-docs.md) · [check-play-signing design](../check-play-signing/design.md) · [cloud-hsm-signing design](../cloud-hsm-signing/design.md)

## Summary

The Google Cloud project `keltkey-play-signing` holds the HSM upload key, the two Workload Identity pools and the
state bucket. Today it has no organisation, and the maintainer's personal Google account, which owns the Play
developer account, owns the project and pays for it.

After this change the project lies in the maintainer's Cloud Identity Free organisation. The owner account owns it,
and the organisation's own billing account pays for it. The personal account holds no role in Google Cloud and stays
only the Play owner. E-mail alerts report every signature with the key and every change of the project or the
organisation. A read-only service account without a key lets a reviewer read the setup with a token that the
maintainer creates by impersonation and that is valid for one hour. The check `check-play-signing` knows the new
parts; the alert address and the reviewer's token creators reach it as two repository secrets. `TECHNICAL.md`
describes the organisation, the move, OpenTofu's credentials, the alerts and the reviewer access, and `TESTS.md`
lists the maintainer's checks 473–486.

The maintainer does every step in the Google Cloud console, the Admin console and every `tofu` run himself; this
change prepares them. The maintainer's decisions are M1–M33 in the [design's decision log](design.md#0-decision-log),
with the strength given there; M23–M30 are revision 1 and replace M17, M22 and T7. Everything else is a proposal
(T1–T14, T16, T17).

**Terms.**
- *The project*: `keltkey-play-signing`. *The organisation*: the maintainer's Cloud Identity Free organisation.
  *The domain*: the organisation's domain.
- *The owner account*: the organisation's account that owns the project and nothing else. *The super admin*: the
  organisation's super admin account.
- *The personal account*: the maintainer's Google account that owns the Play developer account.
- *The reviewer account*: the service account `play-signing-reviewer@keltkey-play-signing.iam.gserviceaccount.com`.
- *The reviewer*: whoever the maintainer hands a reviewer token to.
- *The alert address*: the address the alerts are mailed to.
- *The two secrets*: the repository secrets `PLAY_SIGNING_ALERT_EMAIL` (the alert address) and
  `PLAY_SIGNING_REVIEWER_TOKEN_CREATORS` (the organisation identities that may create tokens for the reviewer
  account, a JSON list on one line).
- *The configuration*: `infra/play-signing/`. *The check*: the job `check` of `check-play-signing.yml`.
- *The move*: the maintainer's steps of design §3 from the new billing account to the first passing check.

This spec, the repository and every message name these accounts and the alert address only by the role words above
and by placeholders such as `‹owner account›` (M25).

## Requirement 1: The project in the organisation

1. (M1, MAY) The project lies in the organisation, with the owner account as its owner.
2. (M2, MUST NOT) After step 5 of the move, the personal account holds no role on the project, on the organisation
   or on the organisation's billing account.
3. (M3, MAY) A new billing account in the organisation pays for the project; its payments profile belongs to the
   super admin. The personal account's old billing account is closed after the relink.
4. (M4, MAY) The move follows the order of design §3, with the Owner invitation of the owner account.
5. (M5, MAY) After the project is in the organisation, the organisation grants the domain neither *Project Creator*
   nor *Billing Account Creator*.
6. (M20, MAY) The organisation policies `iam.disableServiceAccountKeyCreation` and
   `iam.disableServiceAccountKeyUpload` are enforced at the organisation.
7. (M26, MAY) The super admin's temporary roles (*Organization Policy Administrator*, *Logs Configuration Writer*)
   are removed after the steps that need them.
8. *Proposal (T2):* the key, its versions, the pools, the providers, the roles and the state stay; nothing is
   created anew, and signing works during and after the move.

## Requirement 2: The alerts

1. (M14, MUST) An e-mail alert reports every `AsymmetricSign` in the project by a principal other than the signing
   pool's (alert B), and every entry of the Admin Activity audit log of the project and of the organisation (alert C).
   (M14, MUST) "Every" is met by this rule: each matching entry is in the alert policy's incident and in the audit log; a mail goes out for the first match and for each later match more than 5 minutes after the policy's previous mail; matches within those 5 minutes get no mail of their own. Check 478 verifies it.
2. (M15, MAY) An e-mail alert reports every `AsymmetricSign` by the signing pool's principal (alert A).
3. (M16, MAY) The super admin creates by hand an organisation log sink that routes the organisation's Admin Activity
   audit log into the project, where alert C sees it. *Proposal (T14):* the sink's destination is the project itself.
   If check 479 shows that alert C does not see the organisation's entries, the move stops before its step 10 and the
   maintainer decides.
4. (M18, MAY) The configuration creates the notification channel and the alert policies. The maintainer reads
   Google's current price before the `apply`.
5. (M23, M28, MAY) The alert address and the reviewer's token creators are the two secrets; the token
   creators' case does not matter, and no rule or validation concerns it; the alert address is used as it is, and the
   secret holds it in exactly the case of `terraform.tfvars` (M33). The check passes them to `tofu` as `TF_VAR_alert_email` and
   `TF_VAR_reviewer_token_creators`. (M23, MAY) The plan compares the real values, so a channel address changed by
   hand is drift: the check's plan row fails, naming only the channel's address in the configuration and the action
   (check 485).
6. (M28, MUST) Both variables are `sensitive`, so the plan shows "(sensitive value)", and each carries a comment that
   its values are not secrets in the sense of credentials, but addresses that should not be published in the public
   repository.
7. (M24, MAY) `::add-mask::` lines are allowed. *Proposal (T8):* the check prints none (acceptance criterion 5,
   test case *no echo*).
8. (M24, MUST NOT) The two values appear in an `env:` block of a step other than from the two secrets themselves, in
   a step output, a printed line, the job summary, an error tail, a committed file, or a resource's name or label
   other than the channel's address. (M30, MAY) Accepted residual: a Google API error in OpenTofu's error tail may
   quote a single token creator; no code is added for it.
9. (M24, MUST NOT) The configuration has a `lifecycle { ignore_changes }` on the channel's labels.
10. *Proposal (T5):* the alert policies' names and texts are those of design §5.

## Requirement 3: The reviewer account

1. (M8, MAY) A service account of the project, without a key file, whose access tokens are created by
   impersonation (one hour) and handed to the reviewer. With it the reviewer reads IAM (the project's, the key
   ring's, the key's, the organisation's), the key ring and the key, the Workload Identity pools and providers, the
   audit logs including the Cloud KMS data-access logs, the alert policies, the organisation policies and the
   project's billing link.
2. (M9, MUST NOT) The reviewer account can sign or change anything, or has a key file.
3. (M10, MUST) Only identities of the organisation can create tokens for the reviewer account. (M28, MAY) The
   members of the secret `PLAY_SIGNING_REVIEWER_TOKEN_CREATORS` can; restricting it to the owner account (the MAY of
   M10) is not used. *Proposal (T4):* the check expects the project's owner and the token creators to be user accounts of the domain.
4. (M11, MAY) The reviewer account holds only predefined roles: on the project *Security Reviewer*, *Cloud KMS
   Viewer*, *Private Logs Viewer* and *Monitoring Viewer*; at the organisation, granted by the super admin by hand,
   *Security Reviewer* and *Organization Policy Viewer*. A narrower predefined role replaces one of them where it
   suffices. (M26, MAY) Its id is `play-signing-reviewer`.
5. (M12, MUST) The documentation, the code and this spec name the user of the reviewer account only as *the
   reviewer*. (M12, MUST NOT) Nothing in the repository names a finding id or an external report.
6. (M13, MAY) `TECHNICAL.md` describes how to create a reviewer token and hand it over.

## Requirement 4: check-play-signing

1. (M19, MAY) The check's custom role `playSigningChecker` keeps its id and its permissions and gains only the read
   permissions that the plan needs for the new resources and that the new rows need.
2. (M19, MAY) The plan covers the alert policies and the channel; no row of their own.
3. (M19, MAY) New or changed rows for what the plan cannot see: the project's service accounts (only the reviewer
   account, enabled, without a user-managed key), the project's policy (the reviewer account's roles, the new
   service agents, the log sink's writer), and the project's organisation (repository variable
   `PLAY_SIGNING_ORGANIZATION`). No row for the organisation's policy and none for the billing link.
4. (M19, MAY) Only the variables the plan needs are added. (M23, MAY) The organisation's domain and number are no
   secrets. (M29, MAY) The domain and the log sink's writer identity are the repository variables
   `PLAY_SIGNING_ORGANIZATION_DOMAIN` and `PLAY_SIGNING_ORG_LOG_SINK_WRITER`; the writer identity is not a secret.
5. (M23, MAY) The check uses the two secrets and no other; this overrules check-play-signing M1 ("no secret") for
   these two values only, which hold no credential (M31).
6. (check-play-signing M3, MUST NOT, kept) The check's identity has no right to sign or to change anything.
7. *Proposal (T8):* the rows, messages and permissions of design §7.

## Requirement 5: OpenTofu and the maintainer's work

1. (M6, MAY) `TECHNICAL.md` describes OpenTofu's credentials both ways. *Proposal (T13):* the preferred one is
   `GOOGLE_OAUTH_ACCESS_TOKEN="$(gcloud auth print-access-token)"`, the option `gcloud auth application-default login`.
2. (M7, MAY) `tofu` may run on a branch. Before running it, the maintainer reads the diff of `infra/play-signing/`,
   including `.terraform.lock.hcl`; after the merge, a run of `check-play-signing` shows that Google Cloud matches
   `main`.
3. (M21, MAY) The state bucket, the provider and the bootstrap stay as they are, apart from the credentials. The
   maintainer signs in with a Chrome profile of the owner account and `gcloud auth login` every hour. The text for
   forks without an organisation and the statement of who can sign are as design §8.
4. (M21, MAY) The maintainer does every console step and every `tofu` run; `TECHNICAL.md` describes them as
   numbered steps, and `TESTS.md` lists the checks. (M26, MAY) The steps include creating the two secrets, with
   values only the maintainer knows; a fork sets its own two secrets.

## Requirement 6: Placeholders and the branch's history

1. (M25, MUST NOT) An address of an organisation account (the super admin, the owner account and the like) or the
   alert address appears in `TECHNICAL.md`, `TESTS.md`, this spec, the code, the tests, the examples or a message.
   They use role words and placeholders such as `‹owner account›`.
2. (M27, MUST) Before the branch's first push and before implementation starts, the branch is one commit on top of
   `origin/main` holding the revised, reviewed spec; no commit reachable from the branch contains an organisation
   account address or the alert address. Later implementation commits come on top of it.
   *Proposal (T17):* the agent does not push the branch until the maintainer has run both searches of check 486 on
   the branch as it will be pushed and reported that they find nothing; before every later push, the agent runs its
   own search (design T17).

## Non-functional requirements

1. `TECHNICAL.md` and code comments describe only the current state, without back-references (the spec may hold the
   history).
2. Every user-visible string of this change (the check's messages and rows, the alert policies' names and texts,
   the variables' error messages, the new text of `TECHNICAL.md` and `TESTS.md`) is the exact text of design §4.3 and §5–§8.
   The implementation uses it verbatim.
3. The workflow rules hold: `permissions: {}` at the top, pinned actions, no `${{` inside `run:`; Python 3 standard
   library only in `check.py`.
4. No secret other than the two secrets and no new service account for the check; the check stays started by hand
   on `main` only.

## Acceptance criteria

1. `python3 .github/workflows/check-play-signing/check-test.py` passes, with the new cases of design §10.1, and
   fails when a constant of `check.py` (the reviewer account's id, its four roles) differs from `main.tf`.
2. `tests/changes.sh`'s test passes; the Gradle gate of the brief passes; `tofu fmt -check` and `tofu validate` pass
   in `infra/play-signing/` where OpenTofu is available, and in the job `play-signing-infra` of the pull request.
3. `main.tf` holds the resources of design §4.2 and nothing else new, and no `ignore_changes`; `playSigningChecker`'s
   permission list in `main.tf` equals `CHECKER_PERMISSIONS` of `check-test.py`, which holds exactly the 24
   permissions of design §7.5.
4. The variables of design §4.3 and the outputs of §4.4 exist with exactly the validation and the messages given
   there; `alert_email` and `reviewer_token_creators` are `sensitive`, with the comments of §4.3; there is no output `check_inputs`;
   `terraform.tfvars.example` holds only `example.com` addresses.
5. In `check-play-signing.yml`, the two secrets appear only as `TF_VAR_alert_email: ${{ secrets.PLAY_SIGNING_ALERT_EMAIL }}`
   and `TF_VAR_reviewer_token_creators: ${{ secrets.PLAY_SIGNING_REVIEWER_TOKEN_CREATORS }}` in the `env:` of the
   step *Check the Google Cloud setup*; no other secret is used. `check.py` reads no state object, and (proposal T8)
   prints no `::add-mask::` line.
6. `check.py` prints no e-mail address of a user or group and writes neither value of the two secrets into standard
   output or the summary (test case *no echo*, design §10.1). The address is used only in the channel's
   `labels.email_address` (design §4.5).
7. `grep` over the changed files and over `git log -p origin/main..HEAD` finds no organisation account address and
   not the alert address (checked by the maintainer, who knows them: check 486, with one pattern per address of the
   super admin, the owner account, every other user account (Cloud Identity) of the organisation, including each token creator, the personal
   account and the alert address), and finds no other name for the
   reviewer, no finding id and no external report.
8. Directly after the consolidation of M27 and before the first implementation commit, `git log origin/main..HEAD`
   shows exactly one commit; every later commit of the branch lies on top of it (M27).
9. The summary's twelve rows and every message are those of design §7.2, §7.4 and §7.6.
10. `TECHNICAL.md` contains the text of design §8.1 verbatim, and its *Specs* table the row of design §8.1.
11. `TESTS.md` contains checks 473–486 of design §8.2, each ⬜.
12. No `TECHNICAL.md` text, comment or test names a state of this pull request that is not its final state.
13. After the move (maintainer): checks 473–486 pass, or their results are recorded.

## Out of scope

A daily personal account in the organisation; Play ownership; a Play Console invitation of the reviewer;
alerts on the Admin console's own settings (Cloud Identity users and admin roles); the reviewer's work itself.
