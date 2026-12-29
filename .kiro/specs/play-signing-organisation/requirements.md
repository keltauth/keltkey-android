# Requirements: play-signing-organisation, the Play signing project in its own Google Cloud organisation

Related: [design](design.md) ("M*n*", "T*n*", "§*n*") · [spec conventions](../../steering/keltkey-specs.md) · [workflow rules](../../steering/keltkey-workflows.md) · [docs rules](../../steering/keltkey-docs.md) · [check-play-signing design](../check-play-signing/design.md) · [cloud-hsm-signing design](../cloud-hsm-signing/design.md)

## Summary

The Google Cloud project `keltkey-play-signing` holds the HSM upload key, the two Workload Identity pools and the
state bucket. Today it has no organisation, and the maintainer's personal Google account, which owns the Play
developer account, owns the project and pays for it.

After this change the project lies in the maintainer's Cloud Identity Free organisation. The owner account owns it,
and the organisation's own billing account pays for it. The personal account holds no role in Google Cloud and stays
only the Play owner. E-mail alerts report every signature with the key and every change of the project. A read-only service account without a key lets a reviewer read the setup with a token that the
maintainer creates by impersonation and that is valid for one hour. The check `check-play-signing` knows the new
parts; the alert address and the reviewer's token creators reach it as two repository secrets. `TECHNICAL.md`
describes the organisation, the move, OpenTofu's credentials, the alerts and the reviewer access, and `TESTS.md`
lists the maintainer's checks 473–489.

The maintainer does every step in the Google Cloud console, the Admin console and every `tofu` run himself; this
change prepares them. The maintainer's decisions are M1–M41 in the [design's decision log](design.md#0-decision-log),
with the strength given there; M23–M30 are revision 1 and replace M17, M22 and T7; M38–M41 are amendment 2 and
replace M16 and M34. Everything else is a proposal (T1–T14, T16–T22, T25–T29; T14, T18, T19 and T21 are
withdrawn by amendment 2, and T22 as far as it concerns the project's sink).

**Amendment 1 (2026-12-29).** After the move, check 479 showed that the organisation's changes do not reach alert C:
the organisation's sink routes them into the project, but no sink of the project stores them. A sink of the project,
managed by OpenTofu, now stores them in the project's bucket `_Default` (M34, Requirement 7); alert B's text also
covers a refused attempt; `TESTS.md` records what the move showed. The reviewer account can also read the billing account's IAM policy (M36, Requirement 3 item 7); checks 487 and 488 are new. Design §17 holds the amendment.

**Amendment 2 (2026-12-29).** The project's sink stored the organisation's entries in `_Default`, but alert C opened
no incident for them: Google's log-based alerts do not evaluate entries of an organisation, even when a sink routes
them into a project. The maintainer decided that the organisation's changes are not alerted (M38): alert C stays for
the project's changes, and its text no longer names the organisation (M39). Both sinks go, the project's through the
configuration and the organisation's by hand, with everything that depended on them (M40, Requirement 8).
`TECHNICAL.md` describes only the result, without a removal step (M41); the removal steps for upstream are in the
pull request's description. Check 487 is withdrawn, 479 is narrowed to the project, and check 489 is new. Design §18
holds the amendment; where it and an earlier part of this document differ, Requirement 8 and §18 hold.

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
   pool's (alert B), and every entry of the Admin Activity audit log of the project (alert C). (M38, MAY; amendment 2)
   The organisation's entries are not alerted; this overrules M14's "and of the organisation".
   (M14, MUST) "Every" is met by this rule: each matching entry is in the alert policy's incident and in the audit log; a mail goes out for the first match and for each later match more than 5 minutes after the policy's previous mail; matches within those 5 minutes get no mail of their own. Check 478 verifies it.
2. (M15, MAY) An e-mail alert reports every `AsymmetricSign` by the signing pool's principal (alert A).
3. (M16, MAY) The super admin creates by hand an organisation log sink that routes the organisation's Admin Activity
   audit log into the project, where alert C sees it. *Proposal (T14):* the sink's destination is the project itself.
   If check 479 shows that alert C does not see the organisation's entries, the move stops before its step 10 and the
   maintainer decides. (Check 479 showed it; the maintainer decided M34, Requirement 7.) *Withdrawn by M40
   (amendment 2):* the organisation's sink is deleted by hand, and the configuration has no sink.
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
7. (M36, MAY; amendment 1) The reviewer account can read the IAM policy of the organisation's billing
   account, so the billing part of check 475 is verifiable: if its organisation roles do not already allow it, the
   super admin grants it *Billing Account Viewer* on that billing account by hand. That role only reads, but also
   shows the billing account's costs, transactions, budgets and prices. The maintainer's words: "The role also shows
   costs and invoices to the reviewer - that's acceptable." (design §17.13; check 488)

## Requirement 4: check-play-signing

1. (M19, MAY) The check's custom role `playSigningChecker` keeps its id and its permissions and gains only the read
   permissions that the plan needs for the new resources and that the new rows need.
2. (M19, MAY) The plan covers the alert policies and the channel; no row of their own.
3. (M19, MAY) New or changed rows for what the plan cannot see: the project's service accounts (only the reviewer
   account, enabled, without a user-managed key), the project's policy (the reviewer account's roles, the new
   service agents), and the project's organisation (repository variable `PLAY_SIGNING_ORGANIZATION`). No row for the
   organisation's policy and none for the billing link. (Amendment 2: the project's policy no longer allows a log sink
   writer, Requirement 8.)
4. (M19, MAY) Only the variables the plan needs are added. (M23, MAY) The organisation's domain and number are no
   secrets. (M29, MAY) The domain is the repository variable `PLAY_SIGNING_ORGANIZATION_DOMAIN`. (Amendment 2, M40:
   the repository variable `PLAY_SIGNING_ORG_LOG_SINK_WRITER` of M29 goes, Requirement 8.)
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

## Requirement 7: The organisation's entries reach alert C (amendment 1; partly withdrawn by amendment 2)

Items 1, 2, 4, 5 and 7 are withdrawn by M38 and M40 (Requirement 8); item 3 holds; item 6 holds as recorded, with the
changes of Requirement 8 item 7.

1. (M34, MAY) A log sink of the project, managed by OpenTofu, stores the entries that the organisation routes into
   the project (log names `organizations/‹org_id›/logs/…`), and only those, in the project's own bucket `_Default`, so
   that alert C sees the organisation's changes. The organisation's sink `play-signing-org-activity` stays as it is.
   The maintainer's reason, verbatim: "Assume other projects need the same notifications, but have different internal
   routing. So Org always sends messages to the project in total, and the project decides how to handle the routing.
   That's clean."
2. *Proposal (T18, T19):* the sink `play-signing-org-entries` of design §17.2; the organisation's number in its filter
   comes from the project's own data (its parent), so no new variable or check input is needed; without an
   organisation there is no such sink.
3. *Proposal (T20):* alert B's documentation text says that the key signed or was asked to sign, and how the entry's
   status tells a refused attempt (nothing signed) from a signature (a misuse unless the reader signed, and only then
   the upload key reset). Alert B still mails a refused attempt by another principal.
4. *Proposal (T21):* `playSigningChecker` gains the one read permission the plan needs for the sink (25 permissions);
   no new row of the check; the summary keeps twelve rows.
5. *Proposal (T22):* `TECHNICAL.md` describes the project's sink and the maintainer's step for a setup without it:
   `tofu plan` and `apply` from the branch of the change, then the change of step 9 of *Moving a project into an
   organisation* again and its mail, then the merge and the check on `main` (design §17.6).
6. *Proposal (T22):* `TESTS.md` records the observations of 2026-12-29, with role words and placeholders only (M25);
   the reviewer account's address may appear:
   - 473: the project's parent is `organizations/107731719982`, state `ACTIVE`.
   - 475: the project's policy names only the owner account as a user; the organisation's policy grants the personal
     account no role; the project is linked to the organisation's new billing account, billing enabled.
   - 476: the organisation's policy holds *Organization Administrator* for the super admin and the reviewer account's
     two roles only; no domain grants and no temporary roles; `iam.disableServiceAccountKeyCreation` and
     `iam.disableServiceAccountKeyUpload` effective with `enforce: true`.
   - 478: a refused `asymmetricSign` by the reviewer account (HTTP 403, 12:28:15 UTC) sent the CRITICAL mail of alert B
     about one minute later, with the key, the version and the principal as labels.
   - 479: partly: alert C mailed the project's own change (10:57 UTC, `SetIamPolicy` by the owner account); the
     organisation's changes did not reach the project. 479 stays partly verified until the change of step 9 is
     repeated after the fix (check 487).
   - 480: `check-play-signing` on `main` at `e66ebdd` passed; its downloaded log shows both secrets only masked and
     no organisation user's address; the job summary reads "The settings are valid" with all twelve rows ✅ and holds no organisation user address and no alert address.
   - 481: `playSigningChecker` has 24 permissions, all reads, stage GA.
   - 482: the reviewer read the key `upload` (HSM, RSA 4096, version 1 enabled), both pools (listed, active), the service
     accounts (only the reviewer's, no user-managed key), the three alert policies (A without severity, B CRITICAL,
     C WARNING, 300 s, one channel each), the e-mail channel (enabled), the IAM policies and the audit logs (partly: 477's entries and the pools' providers not read).
   - 483: `testIamPermissions` grants the reviewer account only reads on the project, the key and its own account; a
     real `asymmetricSign` was refused with HTTP 403 `PERMISSION_DENIED` on `useToSign`.
   - 484: the reviewer account's policy grants `roles/iam.serviceAccountTokenCreator` only to the owner account.
   - 486: before the first push of pull request #117, on its head, which stayed its last commit before the merge, the
     branch's history held no organisation account address and
     no alert address (searched on the maintainer's behalf; the maintainer confirmed "nothing found").
   - 474, 477, 485: not run yet.
   - A new check 487 for the project's sink, the repeated change of step 9 and the role's 25 permissions.

   No record names a run link, a run id or a run number. Where the observations cover only part of a check, the
   check is marked partly verified with the remainder named (design §17.7; M35, MAY, and M37 for 480 and 482: ◩ for 473,
   475, 476, 478, 482, 483 and 484, ✅ for 480, 481 and 486; and 479, partly verified per the brief).
7. (M35, MAY) The facts the project's sink relies on are verified by check 487 (alert C matches the entries the
   sink stores in `_Default`) and the checks of design §17.9; a fallback is decided only if its check fails.

## Requirement 8: No alert for the organisation's changes; the sinks go (amendment 2)

1. (M38, MAY) No alert reports the organisation's changes: no log-based metric and no fourth alert policy. The
   maintainer's aim, verbatim: "The aim was to see when the HSM signs, and when permissions on the HSM change. That
   does not need C. So (c) is ok." and, on what does not need C: ""doesn't need the organisation part of C" -
   correct, that's what I meant." Alerts A and B show signatures and attempts (a right granted at the organisation
   shows through B when it is used); alert C shows the project's changes, including the key ring's and the key's IAM.
2. (M39, MAY) Alert C stays for the project's changes, with its name, condition, filter, labels and severity; its
   documentation text no longer mentions the organisation. *Proposal (T26):* the text of design §18.3.
3. (M40, MAY) The sinks go; the maintainer's words: "remove the sinks." The project's sink `play-signing-org-entries`
   and the log sink writer's `roles/logging.logWriter` binding on the project are removed through the configuration;
   the super admin deletes the organisation's sink `play-signing-org-activity` by hand.
4. *Proposal (T25):* everything that depended on the sinks goes too: the variable and the output
   `org_log_sink_writer`, its line in `terraform.tfvars.example`, the repository variable
   `PLAY_SIGNING_ORG_LOG_SINK_WRITER` and its settings rule, the project's policy's allowance of a log sink writer,
   `logging.sinks.get` in `playSigningChecker` (back to 24 permissions), the matching cases of `check-test.py`, and the
   super admin's temporary role *Logs Configuration Writer* of the setup (design §18.2, §18.4). The summary keeps its
   twelve rows. `FORKING.md` names none of them and does not change.
5. (M41, MUST NOT) `TECHNICAL.md` has back-references to the past. The maintainer's words: "TECHNICAL.md must not
   have backlinks to the past, so it looses the setup step, but does not get a removal step." So `TECHNICAL.md` loses
   the organisation sink's setup step and everything that depends on it, and gets no removal step. (M41, MAY) The
   removal steps for upstream are in the pull request's description only; this spec describes them (design §18.7).
   `FORKING.md` and comments also describe only the current state (non-functional requirement 1).
6. *Proposal (T27):* the texts of `TECHNICAL.md` of design §18.5.
7. *Proposal (T28):* `TESTS.md` records the observations of 2026-12-29, with role words and placeholders only (M25),
   and no run link, run id or run number:
   - 479 (narrowed to the project): passed for the project's changes (alert C mailed `SetIamPolicy`, `UpdateRole` and
     `CreateSink` by the owner account); the organisation part is withdrawn (log-based alerts do not evaluate
     organisation entries).
   - 487: withdrawn, with the observation (the entries arrived in `_Default`; no incident; Google's documentation).
   - 488: passed (the billing account's policy grants *Billing Account Administrator* and *Billing Account User* only
     to accounts of the organisation's domain; the personal account holds no role; the reviewer account's organisation roles gave the read, *Billing
     Account Viewer* was not granted); 475 keeps only the closing of the
     old billing account as its remainder.
   - 478: alert B's text of amendment 1 is in place (read with the reviewer's token after the `apply` of amendment 1).
   - 474 and 481 lose their notes on the project's sink.
   - A new check 489 for the removal (design §18.6).
8. *Proposal (T29):* the upstream removal runs in the order of design §18.7, so that no step fails: the super admin
   deletes the organisation's sink first, then the owner account applies the change from its branch, then the
   maintainer deletes the repository variable, then the merge and `check-play-signing` on `main`. Before the merge,
   `check-play-signing` on `main` is not started.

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

1. `python3 .github/workflows/check-play-signing/check-test.py` passes, with the new cases of design §10.1, as §17.10 and §18.9
   amend them, and fails when a constant of `check.py` (the reviewer account's id, its four roles) differs from `main.tf`.
2. `tests/changes.sh`'s test passes; the Gradle gate of the brief passes; `tofu fmt -check` and `tofu validate` pass
   in `infra/play-signing/` where OpenTofu is available, and in the job `play-signing-infra` of the pull request.
3. `main.tf` holds the resources of design §4.2, as §18.2 amends it, and nothing else new, and no `ignore_changes`;
   `playSigningChecker`'s permission list in `main.tf` equals `CHECKER_PERMISSIONS` of `check-test.py`, which holds
   exactly the 24 permissions of design §7.5 (amendment 2, §18.4).
4. The variables of design §4.3 and the outputs of §4.4, except `org_log_sink_writer` (§18.2), exist with exactly
   the validation and the messages given there; `alert_email` and `reviewer_token_creators` are `sensitive`, with the comments of §4.3; there is no output `check_inputs`;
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
9. The summary's twelve rows and every message are those of design §7.2, §7.4 and §7.6, as §18.4 amends them.
10. `TECHNICAL.md` contains the text of design §8.1 verbatim, as §17.6, §17.13 and §18.5 amend it, and its *Specs* table the row of design §8.1.
11. `TESTS.md` contains checks 473–486 of design §8.2 with the status lines of design §17.7, and checks 487 and 488 of §17.7 and §17.13, as §18.6 amends them, and check 489 of §18.6.
12. No `TECHNICAL.md` text, comment or test names a state of this pull request that is not its final state.
13. After the move (maintainer): checks 473–489 pass, or their results are recorded; 487 is withdrawn.
14. *Withdrawn by amendment 2 (criterion 19).* Was: `main.tf` holds `google_logging_project_sink.org_entries` exactly as design §17.2, with the comments of §17.2;
    the organisation's sink is not managed by the configuration; `check-test.py`'s configuration test of §17.10
    passes and fails when the sink's name, destination bucket or the use of `data.google_project.this.org_id`
    differs.
15. Alert B's `documentation.content` is the text of design §17.3; its name, condition, filter, labels and severity
    are unchanged.
16. `TECHNICAL.md` contains the six changes of design §17.6 verbatim, as §18.5 amends them, and describes only the current state.
17. *Withdrawn by amendment 2 (criterion 21).* Was: `tofu plan` on the branch, against the project as it is, shows 1 to add and 2 to change (design §17.5); after
    `apply`, the change of step 9 of the move mails alert C (check 487, maintainer).
18. `TECHNICAL.md` contains the two texts of design §17.13 verbatim (step 6 of *The organisation* is step 5 since
    amendment 2), and `TESTS.md` check 488.
19. `main.tf` has no `google_logging_project_sink` and no `google_project_iam_member.org_log_sink_writer`; `variables.tf`,
    `outputs.tf` and `terraform.tfvars.example` have no `org_log_sink_writer`; `check-play-signing.yml` and `check.py`
    have no `ORG_LOG_SINK_WRITER`; `git grep -n -E 'org_log_sink_writer|ORG_LOG_SINK_WRITER|play-signing-org-entries|play-signing-org-activity|logging\.sinks\.get|logging\.logWriter|_Default'`
    outside `.kiro/specs/` and `TESTS.md` finds only the lines of `check-test.py`'s cases of design §18.9 (a
    `roles/logging.logWriter` binding fails the row *The project's policy*; no `ORG_LOG_SINK_WRITER` reaches the plan).
20. Alert C's `documentation.content` is the text of design §18.3, and its comment and `main.tf`'s top comment are
    those of §18.2; alert C's name, condition, filter, labels and severity are unchanged. `check-test.py` passes with
    the cases of §18.9 and fails when `main.tf` gains a `google_logging_project_sink` or a
    `google_project_iam_member` resource other than `checker` and `reviewer`.
21. `tofu plan` on the branch, after the organisation's sink is deleted and `org_log_sink_writer` is removed from
    `terraform.tfvars`, shows 0 to add, 2 to change and 2 to destroy (design §18.7); after the merge,
    `check-play-signing` on `main` passes (check 489, maintainer).
22. `TECHNICAL.md` contains the texts of design §18.5 verbatim and no removal step and no reference to the sinks
    (M41); the pull request's description holds the removal steps of §18.7.

## Out of scope

Alerts on the organisation's changes (amendment 2); a daily personal account in the organisation; Play ownership; a Play Console invitation of the reviewer;
alerts on the Admin console's own settings (Cloud Identity users and admin roles); the reviewer's work itself.
