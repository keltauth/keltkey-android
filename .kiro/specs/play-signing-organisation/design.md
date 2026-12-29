# KeltKey — Design: play-signing-organisation, the Play signing project in its own Google Cloud organisation

Related: [requirements](requirements.md) ("R*n*") · [spec conventions](../../steering/keltkey-specs.md) · [workflow rules](../../steering/keltkey-workflows.md) · [docs rules](../../steering/keltkey-docs.md) · [check-play-signing design](../check-play-signing/design.md) · [cloud-hsm-signing design](../cloud-hsm-signing/design.md)

**Citation style.** This spec's maintainer decisions are **M1–M41** (M23–M30 are revision 1, 2026-12-29; M31–M33 are his instructions of the approval and the plan step, 2026-12-29; M34–M37 are amendment 1, 2026-12-29, §17; M38–M41 are amendment 2, 2026-12-29, §18), its proposals **T1–T14**, **T16–T22**, **T25–T29** (T15 is confirmed as M29, T23 as M36, T24 as M37; T18–T24 are amendment 1, T25–T29 amendment 2; T14, T18, T19 and T21 are withdrawn by amendment 2, and T22 as far as it concerns the project's sink). Decisions of earlier
specs are qualified with their spec folder name. In the configuration, the script and the workflow, the first
citation in a comment is qualified (`play-signing-organisation M9`).

## 0. Decision log

### Maintainer decisions

A MAY is a decision the maintainer stated or confirmed without a keyword; this design follows it and it binds no
later change. A MUST or MUST NOT is checked strictly; §12 says how.

| # | Strength | Decision | Overrules |
|---|---|---|---|
| M1 | MAY | **The project moves into the organisation, with the owner account as its owner** instead of the personal account. | **cloud-hsm-signing M12** and its R2.4 text, as far as the owner is the Google account that owns the Play developer account |
| M2 | MUST NOT | **The personal account holds a role on the project, on the organisation or on the organisation's billing account** after step 5 of the move (§3). It stays only the Play owner. | — |
| M3 | MAY | **Billing:** a new billing account in the organisation, with the payments profile on the super admin; the project is relinked to it; the personal account's old billing account is closed after the relink. | **cloud-hsm-signing M12**, as far as the billing account is the personal account's |
| M4 | MAY | **The order of the move** as §3, with the Owner invitation for the owner account (its mail arrives). | — |
| M5 | MAY | **The domain-wide grants *Project Creator* and *Billing Account Creator* of `domain:‹domain›` are removed** at the organisation after the project is in it. | — |
| M6 | MAY | **OpenTofu's credentials:** `TECHNICAL.md` describes both `GOOGLE_OAUTH_ACCESS_TOKEN="$(gcloud auth print-access-token)"` and `gcloud auth application-default login`. | **cloud-hsm-signing design §6** (the bootstrap), as far as it uses application-default credentials only |
| M7 | MAY | **`tofu` on a branch stays allowed.** Before running `tofu` on a branch, the maintainer reads the diff of `infra/play-signing/`, including `.terraform.lock.hcl` (new providers, modules, `external` data sources, `local-exec`). After the merge, a run of `check-play-signing` shows that Google Cloud matches `main`. | — |
| M8 | MAY | **A read-only identity for the reviewer:** a service account of the project without a key file, with read-only roles on the project and, where needed, the organisation, whose access tokens the maintainer creates by impersonation (one hour) and hands to the reviewer. It reads IAM, the key ring and key, the Workload Identity pools, the audit logs including the KMS data-access logs, the alert policies and the billing link. | **cloud-hsm-signing M16** and **check-play-signing M4**, as far as the project has no service account |
| M9 | MUST NOT | **The reviewer account can sign or change anything, or has a key file.** | — |
| M10 | MUST; MAY where stated | **Only identities of the organisation can create tokens for the reviewer account.** Restricting it to the owner account is a MAY. | — |
| M11 | MAY | **The reviewer account has only predefined roles, no custom role:** on the project *Security Reviewer*, *Cloud KMS Viewer*, *Private Logs Viewer* and *Monitoring Viewer*; at the organisation, granted by the super admin by hand, *Security Reviewer* and *Organization Policy Viewer*; fewer or narrower predefined roles where they suffice. The check keeps its custom role `playSigningChecker`, not renamed, with only the additions of M19. | — |
| M12 | MUST; MUST NOT where stated | **The documentation, the code and this spec call the user of the reviewer account only *the reviewer*.** Nothing in the repository names a finding id or an external report (MUST NOT). | — |
| M13 | MAY | **The reviewer's token steps are described in `TECHNICAL.md` only.** | — |
| M14 | MUST | *(Amendment 2: M38 removes the organisation from alert C; the rest holds.)* **Alerts B and C:** an e-mail alert on every `AsymmetricSign` by a principal other than the signing pool's (B), and one on every Admin Activity audit log entry of the project and the organisation (C). "Every" is met by this rule (maintainer, 2026-12-29, MUST): each matching entry is in the alert policy's incident and in the audit log; a mail goes out for the first match and for each later match more than 5 minutes after the policy's previous mail; matches within those 5 minutes get no mail of their own. | **check-play-signing M10**, as far as nothing is notified about the Google Cloud setup |
| M15 | MAY | **Alert A:** an e-mail alert on every `AsymmetricSign` by the signing pool's principal. A, B and C are three separate alert policies. | — |
| M16 | — (was MAY) | *Replaced by M40 (amendment 2).* Was: **the super admin creates an organisation log sink by hand** that routes the organisation's Admin Activity audit log into the project, for alert C. | — |
| M17 | — (was MUST NOT) | *Replaced by M23 and M24 (revision 1).* Was: the alert address only in the local `terraform.tfvars` and in the state's output `check_inputs`, which the check read; no GitHub variable or secret held it. | — |
| M22 | — (was MAY) | *Replaced by M23 and M24 (revision 1).* Was: the variable and the output `check_inputs` `sensitive`, and the check masked the values with `::add-mask::`. | — |
| M18 | MAY | **The alerts are created by OpenTofu;** the maintainer reads Google's current price before the `apply`. | — |
| M19 | MAY | **check-play-signing:** the alert policies and the channel are covered by the plan (with the read permissions the plan needs); new or changed rows for the project's service accounts and their keys, for the unexpected principals in the project's policy and for the project's organisation; no row for the organisation's policy and none for the billing link; only the variables the plan needs. | **check-play-signing M4**, as far as its assertions name the project's policy's members and the absence of service accounts |
| M20 | MAY | **The super admin enforces `iam.disableServiceAccountKeyCreation` and `iam.disableServiceAccountKeyUpload`** at the organisation where they are not enforced yet, with a check in `TESTS.md`. | — |
| M21 | MAY | **Kept and described:** the state bucket, the provider and the bootstrap stay (apart from M6); the maintainer signs in with a Chrome profile of the owner account and `gcloud auth login` every hour; a fork without an organisation follows the same steps with its own account as owner; `TECHNICAL.md` states who can sign (the signing workflow, the owner account, the super admin) and that alert B reports each signature outside the workflow. The maintainer performs every console step and every `tofu` run; the change prepares them as numbered steps in `TECHNICAL.md` and checks in `TESTS.md`. | — |
| M23 | MAY | **The alert address and the reviewer's token creators are GitHub repository secrets:** `PLAY_SIGNING_ALERT_EMAIL` (the alert address) and `PLAY_SIGNING_REVIEWER_TOKEN_CREATORS` (the organisation identities that may create tokens for the reviewer account, a JSON list on one line; kept by M28). The maintainer's reason: GitHub masks secrets everywhere in the log, including a step's `env:` display, before they can be shown; a repository variable is not masked in time; the logs and job summaries of this public repository can be read by any signed-in GitHub account (anonymous download through the API is refused with 403; run and job lists are public), and they are kept 90 days unless deleted. The check passes the secrets to `tofu` as `TF_VAR_…`. The variables stay `sensitive = true`, so the plan shows "(sensitive value)". The plan compares the real values, so a change of the address by hand is drift. A fork sets its own two secrets. Not secrets: the organisation's domain and the organisation's number (it stays the repository variable `PLAY_SIGNING_ORGANIZATION`); whether the log sink's writer identity is a secret is left to the spec (decided by M29: it is not). That repository secrets are available to workflows on any branch pushed by a writer is accepted by the maintainer and is not a problem. | **check-play-signing M1** ("the check uses no secrets"), for these two values only; **check-play-signing M5**, as far as these two values are masked in the log. Replaces **M17**, **M22** and **T7** |
| M24 | MUST NOT; MAY where stated | **Where the values never appear, and what goes away.** The two values never appear in an `env:` block of a step other than from the secrets themselves, in a step output, a printed line, the job summary or an error tail; the alert address appears in no committed file and in no resource's name or label other than the channel's address (MUST NOT, kept from M17). No `lifecycle { ignore_changes }` on the channel's labels, because it would hide drift (MUST NOT). No state read by the check, no output `check_inputs`, no redaction code for these values, and no test cases *masking* and *redaction* built on them; `::add-mask::` lines at most a MAY (these removals MAY). Kept: the `sensitive` marks, and a test or check that a run's log and the repository contain neither value. | replaces §7.2 of rounds 1–3 as far as it was built on `check_inputs` |
| M25 | MUST NOT | **The public repository and the spec use placeholders and role words only.** No real account address of the organisation (the super admin, the owner account and the like) and not the alert address appear anywhere in `TECHNICAL.md`, the spec (requirements and design), code, tests, examples or messages. They say "the super admin", "the owner account", "the personal account", and use placeholders such as `‹owner account›` in commands. A fork uses its own accounts in the same way. The real values live in the two secrets and in the maintainer's notes. A `grep` over the changed files finds no organisation account address and no alert address (the maintainer, who knows them, runs it: check 486). | — |
| M26 | MAY | *(Amendment 2: the setup's temporary Logs Configuration Writer goes with the sink, T25; the rest holds.)* **Kept and added:** the reviewer account `play-signing-reviewer` and the super admin's temporary roles (*Organization Policy Administrator*, *Logs Configuration Writer*, removed afterwards) stay as decided; the maintainer's steps include creating the two secrets, with values he knows; the `TESTS.md` checks name the two secrets without values, with placeholders only; the independent review round after this revision checks that no real address remains anywhere in the spec text and that M23–M26 are met. | — |
| M27 | MUST | **One commit before the first push.** The branch's earlier spec commits contain real account addresses, and the branch has never been pushed. Before the first push, and before implementation starts, the branch is consolidated into one commit on top of `origin/main`: on the same branch, `git reset --soft 2051f79` and one new commit with the revised, reviewed spec (no force push is needed). Afterwards `git log origin/main..HEAD` has exactly one commit, and no commit reachable from the branch contains an organisation account address or the alert address. Later implementation commits come on top of that one commit. | — |
| M28 | MAY; MUST where stated | **The list secret stays, case does not matter, and both variables are masked with a comment** (maintainer, 2026-12-29; his words in §16). The repository secret `PLAY_SIGNING_REVIEWER_TOKEN_CREATORS` stays as M23 has it, a JSON list of the organisation's identities that may create tokens for the reviewer account; the MAY of M10 (restricting this to the owner account) is not used (MAY). His reason: "Verbatim inputs from GitHub are masked by github, tofu output is masked by tofu." Case in the secrets does not matter: no lower-case rule for either secret and no validation of case (MAY). Both variables, `alert_email` and `reviewer_token_creators`, are masked (`sensitive = true`), each with a comment that the values are not secrets in the sense of credentials, but addresses that should not be published in the public repository (MUST, his word "must"). | keeps the list of **M23**; replaces the single secret `PLAY_SIGNING_OWNER_ACCOUNT` of the first draft of revision 1 |
| M29 | MAY | *(Amendment 2: `PLAY_SIGNING_ORG_LOG_SINK_WRITER` and the output `org_log_sink_writer` go by M40 and T25; the rest holds.)* **The check's other plan inputs are repository variables, not secrets** (maintainer, 2026-12-29: "true", confirming T15): `PLAY_SIGNING_ORGANIZATION_DOMAIN` (output `organization_domain`) and `PLAY_SIGNING_ORG_LOG_SINK_WRITER` (output `org_log_sink_writer`, optional). The writer identity is not a secret: it names only Google's logging service agent and the organisation's number, which M23 keeps as the repository variable `PLAY_SIGNING_ORGANIZATION`; nobody signs in as it or creates its tokens; it lies in the project's IAM policy, which the check reads anyway; the row *The project's policy* prints only how many writers there are, and the settings message shows a malformed value, as check-play-signing M5 allows. | — |
| M30 | MAY | **Accepted residual: one token creator in a Google API error** (maintainer, 2026-12-29: "that's acceptable"). A Google API error inside OpenTofu's error tail, which the check prints, could quote a single member of `PLAY_SIGNING_REVIEWER_TOKEN_CREATORS`. It is not the whole secret, so GitHub does not mask it, and it is not OpenTofu's own diagnostic, so `sensitive` does not cover it. It needs a broken list or a deleted account, is rare, and would show one organisation address in a run log. No code is added for it. | **M24**, as far as this one case in the error tail is concerned |
| M31 | MAY | **"No secret" means no secret that holds a credential** (maintainer, 2026-12-29). check-play-signing M1's "no secret" means no GitHub secret that holds a static credential; M23 overrules it only for secrets that hold no credential. The workflows paragraph of `TECHNICAL.md` says it in that sense (§8.1). | **check-play-signing M1**, as far as secrets without a credential are concerned |
| M32 | MAY | **FORKING.md §7 gets the text of §8.1** (maintainer, 2026-12-29). | — |
| M33 | MAY | **The alert address is not lowered** (maintainer, 2026-12-29). The secret `PLAY_SIGNING_ALERT_EMAIL` is written in exactly the case of `alert_email` in `terraform.tfvars`, and `TECHNICAL.md` says so in step 8. His reason: `lower()` could create the drift itself if the address was not lower case when applied. | — |
| M34 | — (was MAY) | *Replaced by M40 (amendment 2).* Was: **A sink in the project stores the entries the organisation routes in** (maintainer, 2026-12-29, amendment 1: "So, yes, please go for (a)"). A log sink of the project, managed by OpenTofu, whose filter matches only the entries the organisation routes into the project (log names `organizations/‹org_id›/logs/…`), with the project's own bucket `_Default` as its destination, so that alert C sees the organisation's changes. The organisation's sink `play-signing-org-activity` stays as it is: its destination stays the project as a whole. His reason, verbatim: "Assume other projects need the same notifications, but have different internal routing. So Org always sends messages to the project in total, and the project decides how to handle the routing. That's clean." So the organisation routes to the project as a whole, and the project's own sinks decide where routed entries are stored. | **T14**, as far as T14 assumed that routed entries reach alert C without a sink of the project |
| M35 | MAY | **How amendment 1's open facts are settled, and the markers of the records** (maintainer, 2026-12-29, answers to §17.11). Q1: "accepted as stated": check 487 verifies that alert C matches the entries that the project's sink stores in `_Default`; the fallback of §17.9 is decided only if 487 fails. The same for Q2–Q6 with their checks and fallbacks. The markers of §17.7 (the brief's Q7): "agreed": ◩ with the remainder named for 473, 475, 476, 478, 483 and 484, ✅ for 480, 481, 482 and 486 (§17.7). | — |
| M36 | MAY | **The reviewer reads the billing account's IAM policy** (maintainer, 2026-12-29, accepting T23 of §17.13). If the reviewer's token cannot already read the IAM policy of the organisation's billing account, the super admin grants the reviewer account *Billing Account Viewer* (`roles/billing.viewer`) on that billing account by hand; check 488. On the role also showing costs and invoices, his words, verbatim: "The role also shows costs and invoices to the reviewer - that's acceptable." | — |
| M37 | MAY | **The markers of 480 and 482** (maintainer, 2026-12-29, answer to T24 at the approval pause). 480 is ✅: he read the job summary of `check-play-signing` on `main` at `e66ebdd` himself: "The settings are valid", the heading "Google Cloud setup of the Play upload signing: passed", project `keltkey-play-signing` (number 168717368465), all 12 rows ✅ (the settings; no changes pending; the project's organisation 107731719982; the HSM key; the keys of the key ring; the key ring's policy; the key's policy; the project's policy: one owner, a user account of the organisation's domain, 0 service agents, `playSigningChecker` for the check pool, the reviewer's four roles, 1 log sink writer, KMS audit logs DATA_READ and DATA_WRITE; only the reviewer's service account, enabled, no key, tokens only for accounts of the organisation's domain; the signing pool and the check pool each with one provider `github-actions` with the expected condition and mapping; the check's own rights), and the summary contains no organisation user address and no alert address. 482 stays ◩ with its remainder (the `logging read` of 477's entries, 477 not run yet; the reviewer's read of the pools' providers; the check's summary shows both providers as expected). | **T24**, for 480 |
| M38 | MAY | **No alert for the organisation's changes** (maintainer, 2026-12-29, amendment 2, choosing option (c)). No log-based metric and no fourth alert policy. His words, verbatim: "The aim was to see when the HSM signs, and when permissions on the HSM change. That does not need C. So (c) is ok." and, on the reading that it does not need the organisation part of alert C: ""doesn't need the organisation part of C" - correct, that's what I meant." Alerts A and B show signatures and attempts (a right granted at the organisation shows through B when it is used); alert C shows the permission changes in the project, including the key ring's and the key's IAM. | **M14**, as far as alert C covers the organisation's Admin Activity entries. It settles M35's Q1: check 487 failed, and the fallback of §17.9 Q1 (a metric and a fourth policy) is not used |
| M39 | MAY | **Alert C stays for the project's changes; its text no longer mentions the organisation** (maintainer, 2026-12-29, amendment 2). | **T5**, as far as alert C's text of §5 names the organisation |
| M40 | MAY | **Remove the sinks** (maintainer, 2026-12-29, amendment 2: "remove the sinks."). The project's sink `play-signing-org-entries` and the log sink writer's `roles/logging.logWriter` binding on the project are removed through the configuration; the super admin deletes the organisation's sink `play-signing-org-activity` by hand. | **M16**, **M34** |
| M41 | MUST NOT; MAY where stated | **`TECHNICAL.md` has no back-references to the past** (maintainer, 2026-12-29, amendment 2). His words, verbatim: "TECHNICAL.md must not have backlinks to the past, so it looses the setup step, but does not get a removal step." So `TECHNICAL.md` loses the setup step of the organisation's sink and everything that depends on it, and gets no removal step (MUST NOT). The removal steps for upstream go only into the pull request's description, and this spec may describe them (MAY, as the brief records his decision). | — |

### Proposals (technical decisions, not confirmed by the maintainer)

| # | Decision | Where |
|---|---|---|
| T1 | **The steps of the move** in detail, with the commands of §3. | §3 |
| T2 | **The configuration's new resources and variables** as §4: five more APIs, the reviewer account with an authoritative IAM policy, its four project roles, the log sink writer's binding, the channel and three alert policies, the outputs `reviewer_service_account`, `organization_domain` and `org_log_sink_writer`. | §4 |
| T3 | **The reviewer account's id** `play-signing-reviewer` (kept by M26). | §4.2 |
| T4 | **M10 by layers:** the variable's validation, the authoritative policy of the account, the check's row, and alert C. | §4.3, §12 |
| T5 | **The alert policies** with the filters, names and texts of §5. | §5 |
| T6 | **The reviewer token** by `gcloud auth print-access-token --impersonate-service-account`, as §6. | §6 |
| T7 | *Replaced by M23 (revision 1).* Was: the check's inputs for the new variables from the state's output `check_inputs`, masked in the log. | — |
| T8 | **The check's rows, messages and permissions** as §7. | §7 |
| T9 | **Documentation** as §8. | §8 |
| T10 | **Tests** as §10. | §10 |
| T11 | **Facts not verified from here** and their checks, as §11. | §11 |
| T12 | **The organisation's own steps** (the super admin's temporary roles, the sink, the reviewer's organisation roles) as §3 (the temporary roles kept by M26). | §3 |
| T13 | **OpenTofu's credentials:** the access token `GOOGLE_OAUTH_ACCESS_TOKEN="$(gcloud auth print-access-token)"` is the preferred path, application-default credentials the option (M6 leaves the choice to the spec). | §8.1 |
| T14 | *Withdrawn by M40 (amendment 2).* **The organisation's log sink writes into the project itself** (destination `logging.googleapis.com/projects/‹project_id›`, its writer with `roles/logging.logWriter` on the project), so that its entries pass through the project's Log Router, where log-match alert conditions are evaluated. Alternative not chosen: the bucket `_Default` as destination with a bucket-scoped log-based metric and a metric-threshold policy for C's organisation half (two more resources and a further permission of `playSigningChecker`). *Amendment 1:* check 479 showed that the routed entries pass the project's Log Router but no sink of the project stores them, and alert C does not see them; M34 adds the project's sink, and the destination of the organisation's sink stays. | §4.2, §8.1, §17 |
| T15 | *Confirmed as M29 (revision 1).* | §4.4, §7.2 |
| T16 | **Why the `sensitive` marks matter for the log too:** OpenTofu's diagnostics of a failed plan (validation and expression errors) show a non-sensitive variable's value, and the check prints the last 20 lines of `tofu`'s error stream; the marks of M28 keep both values out of OpenTofu's part of that tail. | §4.3, §4.5, §7.2 |
| T17 | **The first push waits for check 486.** M27 requires that no commit reachable from the branch contains an organisation account address or the alert address when the branch is first pushed, and M25 leaves the search to the maintainer, who alone knows the addresses. So the agent does not push the branch until the maintainer has run both searches of check 486 on the branch as it will be pushed and reported that they find nothing. The implementation plan has a numbered step for this right before its first `git push`: the workflow pauses there (send_message, severity warning). If a search finds an address, the agent removes it from the files, consolidates again (`git reset --soft 2051f79`, one commit with the spec, the implementation commits rebuilt on top) and asks again. Before every later push of the branch, the agent searches the checkout and `git log -p origin/main..HEAD` case-insensitively (`git grep -n -i -F`, `grep -n -i -F`) for `@‹domain›`, using the real domain, and for each organisation address and the alert address named in the workflow's notes outside the repository. It never writes these patterns into a file of the repository, a commit message or a log line. On a hit it does not push. If the hit is in a commit not yet pushed, it removes the address and rewrites only the unpushed commits. If the hit is already pushed, it stops and asks the maintainer (send_message, severity warning). | §8.2 check 486, §12 M25, §12 M27 |
| T18 | *Withdrawn by M40 (amendment 2).* **The project's sink** (M34): `google_logging_project_sink.org_entries`, name `play-signing-org-entries`, destination `logging.googleapis.com/projects/‹project_id›/locations/global/buckets/_Default`, filter `logName=~"^organizations/‹org_id›/logs/"`, the project's logging service agent as writer (`unique_writer_identity = true`) and no IAM grant for it (a sink that writes into a bucket of its own project needs none), created only when the project lies in an organisation. | §17.2 |
| T19 | *Withdrawn with T18 (amendment 2).* **The organisation's number in the filter comes from the data source** `data.google_project.this.org_id`, which the configuration already reads; no new variable and no new plan input of the check. Alternative not chosen: a variable `organization_id`, which `terraform.tfvars` and the check (`TF_VAR_organization_id` from `PLAY_SIGNING_ORGANIZATION`) would both have to set, and which could differ from the project's real parent. | §17.2 |
| T20 | **Alert B's documentation text also covers a refused attempt** and tells the two apart by the entry's status: a status code other than 0 (for example 7, `PERMISSION_DENIED`) signed nothing; an entry without one is a signature, and only that one leads to the upload key reset. Alert B's filter, its labels and its severity stay; a refused attempt by another principal still mails. | §17.3 |
| T21 | *Withdrawn by T25 (amendment 2).* **check-play-signing:** `playSigningChecker` gains `logging.sinks.get` (25 permissions), so that the plan can refresh the project's sink; no new row, because the plan covers the managed sink. The summary keeps its twelve rows. | §17.4 |
| T22 | *Withdrawn as far as the project's sink is concerned (amendment 2, T27, T28); text 5 of §17.6 and the records of §17.7 hold as §18.6 amends them.* **Documentation and records:** the texts of §17.6 in `TECHNICAL.md` (including the step for a setup that lacks the project's sink: `plan` and `apply` on the branch, then the test of step 9 of the move again), the records of checks 473–486 and the new check 487 of §17.7 in `TESTS.md`. | §17.6, §17.7 |
| T23 | *Confirmed as M36 (amendment 1).* | §17.13 |
| T25 | **What goes with the sinks** (M40): the variable, the output and the example line `org_log_sink_writer`; the repository variable `PLAY_SIGNING_ORG_LOG_SINK_WRITER`, its `env:` entries and its settings rule; the project's policy's allowance of a log sink writer (such a binding now fails the row like any other service account's role); `logging.sinks.get` in `playSigningChecker` (24 permissions, because no remaining read needs it); the super admin's temporary role *Logs Configuration Writer* of the setup; the matching cases of `check-test.py`. | §18.2, §18.4 |
| T26 | **Alert C's documentation text** without the organisation (M39). | §18.3 |
| T27 | **`TECHNICAL.md`** describes only the current state (M41): the texts of §18.5, including that the organisation's changes are not alerted and where they can be read. | §18.5 |
| T28 | **`TESTS.md`:** the records of 474, 475, 478, 479, 481, 487 and 488, the text of 480, and the new check 489. | §18.6 |
| T29 | **The upstream removal in the pull request's description**, in an order in which no step fails. | §18.7 |

### Decisions of earlier specs this spec keeps

Every decision of cloud-hsm-signing, cloud-hsm-cleanup and check-play-signing that the table above does not
overrule holds unchanged, with its strength; among them cloud-hsm-signing M1, M3 (with the owner's exception, M33),
M4, M29 and M32 (MUST), M17 (the configuration grants the signing right to no person), and check-play-signing M3
(MUST NOT: the check's identity has no right to sign or to change), M7 (its pool and provider), M9 and M13 (MUST).
The check still uses no service account (check-play-signing M1); its only secrets are the two of M23 and M28, which hold addresses and no credential, so they overrule check-play-signing M1 only for secrets without a credential (M31). `prepare-play-hsm.yml`,
`.github/actions/sign-bundle-hsm/` and the signing pool do not change.

## 1. Overview

```
organisation ‹domain› (Cloud Identity Free; session control 1 h, security key)
  IAM: super admin Organization Administrator; reviewer account Security Reviewer + Organization Policy Viewer
  policies: no service-account key creation, no key upload
  billing account (payments profile super admin; owner account Billing Account User)
  └─ project keltkey-play-signing (owner: the owner account)
       key ring play-signing / key upload (HSM)  ◄─ signing pool play-signing (unchanged)
       pool github-check → playSigningChecker (+5 read permissions)
       service account play-signing-reviewer (no key)
         token creators: reviewer_token_creators (user accounts of organization_domain)
         roles: Security Reviewer, Cloud KMS Viewer, Private Logs Viewer, Monitoring Viewer
       Cloud Monitoring: channel "Play signing alerts" ──► alert address
         A  AsymmetricSign by the signing pool
         B  AsymmetricSign by anyone else
         C  any Admin Activity entry of the project (the organisation's changes are not alerted, M38)

GitHub repository keltauth/keltkey-android
  secrets PLAY_SIGNING_ALERT_EMAIL, PLAY_SIGNING_REVIEWER_TOKEN_CREATORS ──► check-play-signing (TF_VAR_…)
  variables PLAY_SIGNING_ORGANIZATION, PLAY_SIGNING_ORGANIZATION_DOMAIN
```

(The tree shows the state after amendment 2, §18.) The key, the pools, the roles and the state do not move or change: a project keeps its resources when it changes
its parent and its billing account. The configuration adds the reviewer account, the alerts and their APIs and
extends `playSigningChecker`. The organisation's own settings are steps of the super admin, because the
configuration's one provider acts only inside the project (cloud-hsm-signing M12) and the owner account has no
organisation rights. `check-play-signing` learns the new resources and gives `tofu` the alert address and the
reviewer's token creators from the two secrets (M23, M28); `TECHNICAL.md` describes the result.

**Technology stack (locked).** OpenTofu 1.13.13 in CI (OpenTofu or Terraform 1.10 or later locally) with
`hashicorp/google` `~> 8.12`, unchanged lock file; Cloud Monitoring log-match alert policies
(`google_monitoring_alert_policy` with `condition_matched_log`) and an e-mail notification channel; GitHub Actions
YAML; Python 3.8+ standard library for `check.py` and `check-test.py`; `gcloud` and the consoles for the
maintainer's steps. No new tool, action, provider or module.

## 2. Terms

As in the requirements. In addition: *`‹domain›`* is the organisation's domain; *`‹org_id›`* the organisation's number as
`gcloud organizations list` prints it; *`‹billing_account›`* the new billing account's id. Commands are given with
placeholders: `‹super admin›`, `‹owner account›` and `‹personal account›` for the accounts' addresses, `‹alert address›`
for the alert address, and `‹each organisation account›` for the address of every other user account (Cloud Identity) of the organisation, including
each member of `PLAY_SIGNING_REVIEWER_TOKEN_CREATORS`. This spec and
the repository name no organisation account's address, not the alert address and not the billing account's id (M25).

## 3. The move

Google's rules that fix the order: a project without an organisation can only be moved into one by an account with
*Owner* on the project (`resourcemanager.projects.update`) and *Project Creator* on the organisation; granting
*Owner* on a project without an organisation sends an invitation that the invited account accepts; relinking
billing needs *Billing Account User* on the new billing account and *Owner* (or *Project Billing Manager*) on the
project; the payments profile belongs to the account that creates the billing account. Removing the personal
account before the move means no member outside the domain is in the project's policy when it enters the
organisation, whatever organisation policy (for example domain restricted sharing) is in force there.

Each step is the maintainer's, with the account named. The super admin uses its own Chrome profile and `gcloud`
configuration; the owner account uses a Chrome profile of its own and the `gcloud` configuration
`play-signing` (§8.1).

| # | Account | Step | Afterwards |
|---|---|---|---|
| 0 | — | Read Google's current price of log-based alert policies (M18). | — |
| 1 | super admin | Step 0 of *The organisation* (§8.1). Cloud console, *Billing › Create account*, in the organisation, payments profile on the super admin; then `gcloud billing accounts add-iam-policy-binding ‹billing_account› --member=user:‹owner account› --role=roles/billing.user`. | the account is open; the owner account can link projects to it |
| 2 | personal | Cloud console of the project, *IAM & Admin › IAM › Grant access*: the owner account, role *Owner*. | an invitation mail |
| 3 | owner | Accept the invitation. | two owners |
| 4 | owner | `gcloud billing projects link keltkey-play-signing --billing-account=‹billing_account›`. | the project is paid by the organisation; signing works throughout |
| 5 | owner | *IAM & Admin › IAM*: remove every role of the personal account. | one owner; M2 holds for the project |
| 6 | owner | *IAM & Admin › Settings › Migrate*, destination the organisation. `gcloud projects describe keltkey-play-signing --format='value(parent)'` shows the organisation. | the project is in the organisation |
| 7 | owner | On the branch `play-signing-organisation`: read the diff of `infra/play-signing/` against `main` (M7); fill the new variables into `terraform.tfvars` (`org_log_sink_writer` stays empty); `init`, `plan`, `apply`. | 15 to add, 1 to change, 0 to destroy (§4.6) |
| 8 | super admin | Steps 3–5 of *The organisation* (§8.1): the temporary roles, the key policies, the log sink. | the sink's writer identity is known |
| 9 | owner | `org_log_sink_writer` into `terraform.tfvars`; `plan`, `apply`. | 1 to add; then check 479. If no mail arrives for the organisation's entry, stop here and report (§11). |
| 10 | super admin | Steps 6–8 of *The organisation*: the reviewer's organisation roles, the domain's creator roles removed, the temporary roles removed. | M2, M5, M11 hold at the organisation |
| 11 | maintainer | Step 8 of the one-time setup (§8.1): the repository variables `PLAY_SIGNING_ORGANIZATION` = `‹org_id›`, `PLAY_SIGNING_ORGANIZATION_DOMAIN` and `PLAY_SIGNING_ORG_LOG_SINK_WRITER` from the outputs, and the two secrets `PLAY_SIGNING_ALERT_EMAIL` and `PLAY_SIGNING_REVIEWER_TOKEN_CREATORS` with the values of `terraform.tfvars`; merge the pull request; start `check-play-signing` on `main`. | the check passes (check 480) |
| 12 | personal | *Billing › Account management* of the old billing account: *Close billing account*, once it lists no project. | M3 done |

Checks 473–486 (§8.2) follow the steps they name; check 479 comes after step 9 and before step 10. Until step 9, alert C sees only the project's changes; until
step 11 the check is not run, because the pull request's check workflow on `main` does not yet know the new rows.

**Failures during the move.**
- Step 2's invitation does not arrive: nothing changed; repeat step 2. If it never arrives, stop and report.
- Step 4 is refused (`billing.resourceAssociations.create` denied): step 1's binding is missing; repeat it. The
  project keeps its old billing account meanwhile; nothing else changes.
- Step 6 is refused: the owner account lacks *Project Creator* (the domain grant was removed too early, or the
  console asks for `resourcemanager.projects.move`); the super admin grants
  `roles/resourcemanager.projectCreator` to `user:‹owner account›` at the organisation, the owner
  account repeats step 6, and step 10 removes that binding too. Nothing else changed.
- Step 7's or 9's `apply` is refused by an organisation policy ("not in permitted organization", "do not belong to a
  permitted customer"): fatal for that `apply`, recoverable. The state keeps what was created; signing is not
  affected, because no existing binding changes. Stop and report the message; the maintainer decides on an
  exception before the next `apply`.

## 4. The configuration

### 4.1 Files

`main.tf`, `variables.tf`, `outputs.tf`, `terraform.tfvars.example` change. `backend.tf`, `providers.tf`,
`versions.tf`, `imports.tf` and `.terraform.lock.hcl` do not.

### 4.2 Resources

- `local.services` gains `monitoring.googleapis.com`, `logging.googleapis.com`, `iamcredentials.googleapis.com`
  (impersonation), `cloudbilling.googleapis.com` and `orgpolicy.googleapis.com` (the reviewer's reads of the billing
  link and the organisation policies, quota of the reviewer account's project).
- `google_project_iam_custom_role.checker`: the 5 permissions of §7.5 added; `role_id` and `title` unchanged.
- `google_service_account.reviewer`: `account_id = "play-signing-reviewer"`, `display_name = "Play signing
  reviewer"`, `description = "Read-only access for a reviewer. No key; tokens by impersonation only."`,
  `depends_on = [google_project_service.api]`.
- `data.google_iam_policy.reviewer` with one binding `roles/iam.serviceAccountTokenCreator`,
  `members = sort([for m in var.reviewer_token_creators : lower(m)])`, and `google_service_account_iam_policy.reviewer`
  with it. The policy is authoritative, so any other member or role on the account is drift in the plan. The
  members are lowered so that their case in `terraform.tfvars` and in the secret does not matter (M28).
- `google_project_iam_member.reviewer`, `for_each` over the four roles `roles/iam.securityReviewer`,
  `roles/cloudkms.viewer`, `roles/logging.privateLogViewer`, `roles/monitoring.viewer`, member
  `serviceAccount:${google_service_account.reviewer.email}`. The list is a `local.reviewer_roles`.
- *Removed by amendment 2 (§18.2):* `google_project_iam_member.org_log_sink_writer`: `count = var.org_log_sink_writer == "" ? 0 : 1`,
  role `roles/logging.logWriter`, member `var.org_log_sink_writer`, no condition (T14: the sink writes into the
  project, not into a bucket).
- `google_monitoring_notification_channel.email`: `type = "email"`, `display_name = "Play signing alerts"`,
  `labels = { email_address = var.alert_email }`, `depends_on = [google_project_service.api]`.
- *Removed by amendment 2 (§18.2):* `google_logging_project_sink.org_entries` (amendment 1, M34, T18): §17.2 gives it. For it, `playSigningChecker`
  gains a sixth permission, `logging.sinks.get` (§17.4).
- `google_monitoring_alert_policy.sign_workflow`, `.sign_other`, `.change` (§5), each with
  `notification_channels = [google_monitoring_notification_channel.email.id]`, `combiner = "OR"`, `alert_strategy {
  notification_rate_limit { period = "300s" } auto_close = "1800s" }`, `documentation { mime_type = "text/markdown" }`.

The comment at the top of `main.tf` becomes: "The Cloud HSM signing key and the trust path from GitHub's environment
play-signing to it (check-play-signing M7; cloud-hsm-signing M1, M3, M11, M15, M29, T8-T11), the reviewer's read-only
account and the alerts (play-signing-organisation M8-M11, M14-M18, M23). Two workload identity pools: the signing pool,
whose principal alone has the signing role on the key ring, and the check pool, whose principal alone has the
read-only role on the project. One service account, the reviewer's, without a key."

### 4.3 Variables

All required unless a default is named; the messages are exact.

| Variable | Type | Validation | Message on failure |
|---|---|---|---|
| `alert_email` | `string`, `sensitive = true` | `can(regex("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$", var.alert_email))` | `alert_email must be one e-mail address.` |
| `organization_domain` | `string` | `can(regex("^[a-z0-9]([a-z0-9-]*[a-z0-9])?(\\.[a-z0-9]([a-z0-9-]*[a-z0-9])?)+$", var.organization_domain))` | `organization_domain must be a domain in lower case, for example example.com.` |
| `reviewer_token_creators` | `list(string)`, `sensitive = true` | `length(var.reviewer_token_creators) > 0 && alltrue([for m in var.reviewer_token_creators : can(regex("^user:[^@\\s]+@[^@\\s]+$", lower(m))) && endswith(lower(m), "@${var.organization_domain}")])` | `reviewer_token_creators must hold at least one user: member whose address is in organization_domain, for example user:owner@example.com.` |
| `org_log_sink_writer` | `string`, default `""` | `var.org_log_sink_writer == "" \|\| can(regex("^serviceAccount:[a-z0-9-]+@gcp-sa-logging\\.iam\\.gserviceaccount\\.com$", var.org_log_sink_writer))` | `org_log_sink_writer must be empty or the writer identity of the organisation's log sink, serviceAccount:…@gcp-sa-logging.iam.gserviceaccount.com.` |

(The `\|` in the table stands for `|`.) The descriptions:
- `alert_email`: "The address the alerts are mailed to. Only in terraform.tfvars and in the repository secret PLAY_SIGNING_ALERT_EMAIL; it is never committed."
- `organization_domain`: "The domain of the organisation that holds the project, for example example.com; without an organisation, the domain of the owner's account."
- `reviewer_token_creators`: "The members that may create access tokens for the reviewer's account, as user:… of organization_domain, in any case. Only in terraform.tfvars and, as a JSON list on one line, in the repository secret PLAY_SIGNING_REVIEWER_TOKEN_CREATORS; it is never committed."
- `org_log_sink_writer`: "The writer identity of the organisation's log sink; empty until the sink exists."

`alert_email` carries this comment above `sensitive = true` (M28): "# Not a secret in the sense of a credential,
but an address that should not be published in this public repository; sensitive masks it in OpenTofu's output."
`reviewer_token_creators` carries the same with "addresses": "# Not secrets in the sense of credentials, but
addresses that should not be published in this public repository; sensitive masks them in OpenTofu's output."

A validation error names the variable and never its value (OpenTofu prints the message only; `alert_email` and
`reviewer_token_creators` are also `sensitive`, so an expression error that would show a value shows `(sensitive value)`, T16). It is fatal for `plan` and `apply`, before any call to Google.

`terraform.tfvars.example` gains, after `github_repository_id`:

```
# The alerts' address and the members that may create tokens for the reviewer's account (both never committed; the
# check gets them from the repository secrets PLAY_SIGNING_ALERT_EMAIL and PLAY_SIGNING_REVIEWER_TOKEN_CREATORS),
# and the organisation's domain.
alert_email             = "alerts@example.com"
organization_domain     = "example.com"
reviewer_token_creators = ["user:owner@example.com"]
# The writer identity that the organisation's log sink shows; empty until the sink exists.
org_log_sink_writer     = ""
```

### 4.4 Outputs

- `reviewer_service_account`: description "The reviewer's service account.", value
  `google_service_account.reviewer.email`.
- `organization_domain`: description "The organisation's domain; the repository variable
  PLAY_SIGNING_ORGANIZATION_DOMAIN of check-play-signing.", value `var.organization_domain`.
- `org_log_sink_writer`: description "The writer identity of the organisation's log sink, or empty; the repository
  variable PLAY_SIGNING_ORG_LOG_SINK_WRITER of check-play-signing.", value `var.org_log_sink_writer`.

No output holds the alert address or a token creator (M24). The state holds every value of the configuration in
plain text anyway (the channel's labels and the reviewer account's policy too); the state bucket is private and
readable only by the owner and the check, and the check does not read the state object itself (M24).

### 4.5 The two values in OpenTofu (M23, M24)

The address is used in exactly one place, `labels.email_address` of the channel; the token creators only in
`data.google_iam_policy.reviewer`. No `display_name`, description, filter, documentation text, resource id or other
label contains either or a part of them, and no validation message interpolates a variable. There is no
`lifecycle { ignore_changes }` on the channel (M24): a channel address changed by hand must show as drift.

Behaviour of OpenTofu 1.13.13 (the version CI pins in `play-signing-infra` and `check-play-signing`; `versions.tf`
allows 1.10 or later), verified by the agent with a local configuration that passes a `sensitive` variable into a
map attribute of a `terraform_data` resource and into a `sensitive` output:
- `plan` shows the attribute as `email_address = (sensitive value)`; with a changed address
  `~ email_address = (sensitive value)`, `Plan: 0 to add, 1 to change, 0 to destroy.`, exit code 2 with
  `-detailed-exitcode`.
- The validation error prints the variable's block, the message and the rule's position, never the value.
- `tofu show -json` of a plan and the state file contain the value in plain text.
- The mark follows only the attributes that the configuration sets from the variable. An attribute that the
  provider computes from it is not marked: `terraform_data`'s `output` showed the old address in plain text in the
  plan with the changed address. The channel's `labels` is set by the configuration, so it is marked; whether the
  Google provider computes another attribute from it is checked by 474 (the plan text with a changed address).
  The same holds for `policy_data` of the reviewer account's policy, which the configuration sets from the sensitive
  `reviewer_token_creators`.
- A failed plan's diagnostics (a validation or expression error) show a variable's value unless it is `sensitive`
  (T16).

So the `sensitive` mark protects the plan text that the maintainer reads and shares, and the error stream; it does
not protect anything machine-readable. The check never prints the plan text or the JSON, only the addresses and
actions it derives from them (§7.2), so for the log only the error tail matters, and the marks keep both values out
of OpenTofu's own diagnostics in it. A Google API error in the tail could still quote one token creator: an
accepted residual (M30).

### 4.6 The plans of the move

Step 7: 15 to add (5 APIs, the account, its policy, 4 project roles, the channel, 3 alert policies), 1 to change
(`playSigningChecker`), 0 to destroy; the new outputs. With amendment 1, a project that is already in the
organisation at step 7 gets 16 to add (the project's sink too); the plan of the amendment itself, for the project as
it is, is in §17.5. Step 9: 1 to add (the sink writer's binding). A second
`plan` after each shows no changes. A different count is a reason to answer *no* and report.

## 5. The alerts

The filters use `‹number›` = `data.google_project.this.number`, `‹pool›` = `var.pool_id`. The prefix of the signing
pool's principals: `principal://iam.googleapis.com/projects/‹number›/locations/global/workloadIdentityPools/‹pool›/`
(as in check 449's entries), matched as an anchored regular expression with the dots escaped. In HCL, exactly:

```hcl
locals {
  signing_principal_regex = "^${replace("principal://iam.googleapis.com/projects/${data.google_project.this.number}/locations/global/workloadIdentityPools/${var.pool_id}/", ".", "\\.")}"
}
```

The filters' fragment is written in HCL as
`protoPayload.authenticationInfo.principalSubject=~\"${local.signing_principal_regex}\"`. The filter text that
reaches the Monitoring API then holds one backslash before each dot (for example
`principalSubject=~"^principal://iam\.googleapis\.com/projects/‹number›/locations/global/workloadIdentityPools/play-signing/"`),
which the Logging query language reads as the regular expression `\.`. Two backslashes (`\\.`) would mean a literal
backslash followed by any character and match no principal: that was the first version of this section, and on
2026-12-29 alert A then never fired and alert B fired for every signature of the signing pool; the test
`test_the_alert_filters_escape_a_dot_with_one_backslash` guards it. The project number and `pool_id`
(`[a-z0-9-]`) contain no other character that a regular expression treats specially. In the table below, `‹prefix›`
stands for the unescaped prefix; `^‹prefix›` is `local.signing_principal_regex`.

| Resource | `display_name` | `severity` | Condition `display_name` | Filter |
|---|---|---|---|---|
| `sign_workflow` (A) | `Play upload key used by the signing workflow` | none (unset; the provider refuses `INFO`) | `AsymmetricSign by the signing pool` | `log_id("cloudaudit.googleapis.com/data_access") AND protoPayload.serviceName="cloudkms.googleapis.com" AND protoPayload.methodName="AsymmetricSign" AND protoPayload.authenticationInfo.principalSubject=~"^‹prefix›"` |
| `sign_other` (B) | `Play upload key used outside the signing workflow` | `CRITICAL` | `AsymmetricSign by another principal` | the same with `AND NOT protoPayload.authenticationInfo.principalSubject=~"^‹prefix›"` |
| `change` (C) | `Change in the Play signing project` | `WARNING` | `Admin Activity audit log entry` | `log_id("cloudaudit.googleapis.com/activity")` |

`label_extractors`: A and B `principal = "EXTRACT(protoPayload.authenticationInfo.principalSubject)"` and `email =
"EXTRACT(protoPayload.authenticationInfo.principalEmail)"` (a user's entry may carry only the e-mail); C
`principal = "EXTRACT(protoPayload.authenticationInfo.principalEmail)"` and `method =
"EXTRACT(protoPayload.methodName)"`. `log_id` matches both the project's own entries and the organisation's entries
that the sink routes into the project (their `logName` is `organizations/‹org_id›/logs/…`); the sink's destination
is the project, so these entries pass through the project's Log Router like its own (T14), and the project's sink
`play-signing-org-entries` stores them in its bucket `_Default` (M34, §17.2). A and B contain no
Admin Activity entry and C no data-access entry, so a signature mails once, a change once.

`documentation.content`, exact (Markdown; Google adds the matched entry and the labels):
- A: `A key of the Play signing project signed through the signing workflow's pool: a release or certificate run of prepare-play-hsm. If you did not approve such a run, check the runs of prepare-play-hsm and the environment play-signing.`
- B: the text of §17.3 (amendment 1, T20). The original text was: `A key of the Play signing project signed for a principal outside the signing workflow's pool. Unless you signed yourself, treat it as a misuse of the upload key: check the project's IAM policy and the organisation's, and the audit log, and request an upload key reset in Play Console if the key was misused.`
- C: the text of §18.3 (amendment 2, T26). The original text was: `The Admin Activity audit log of the Play signing project or of its organisation has a new entry: a change of IAM, the audit configuration, a pool or provider, a role, a key, a service account, an alert, a log sink, an organisation policy or the project. If it is not your apply or your step, check the entry in the Logs Explorer.`

Errors: an invalid filter or an unknown field is refused by the Monitoring API at `apply` (fatal for that `apply`,
recoverable by fixing the configuration; the state keeps the rest). A channel whose mail bounces still exists;
check 477 shows that mail arrives.

## 6. The reviewer access

- **Token.** A token creator (a member of `reviewer_token_creators`), signed in: `gcloud auth print-access-token
  --impersonate-service-account=play-signing-reviewer@keltkey-play-signing.iam.gserviceaccount.com`. Google issues a
  token of the reviewer account valid for one hour (the default and the maximum without an organisation policy that
  allows longer). It ends after one hour. To stop all access at once, the owner account disables the account
  (`gcloud iam service-accounts disable …`); the check's row *Only the reviewer's service account* then fails until
  it is enabled again.
- **Hand-over:** over a channel that only the reviewer reads. The reviewer sends it as `Authorization: Bearer ‹token›`
  or uses `gcloud --access-token-file=‹file›`.
- **Reads** (R3.1) and the role that grants each: IAM policies of the project, key ring, key and the reviewer
  account, the custom roles and the pools and providers: *Security Reviewer* on the project; the key ring, key and
  versions: *Cloud KMS Viewer*; the audit logs including data access: *Private Logs Viewer*; the alert policies and
  the channel: *Monitoring Viewer*; the organisation's IAM policy: *Security Reviewer* at the organisation; the
  organisation policies: *Organization Policy Viewer*; the billing link (`cloudbilling` `projects.getBillingInfo`,
  which needs `resourcemanager.projects.get` on the project): the project roles include it. §11 lists which of these
  claims check 482 verifies.
- **Errors.** Impersonation refused (403 `iam.serviceAccounts.getAccessToken`): the caller is not a token creator,
  or the session ended (then `gcloud` asks for `gcloud auth login`); recoverable by signing in again or by the right
  account. A reviewer's read refused with 403: a role lacks the permission; check 482 records it and a follow-up
  change adds the narrowest predefined role that holds it. A token used after its hour: 401.

## 7. check-play-signing

### 7.1 The workflow file

Both script steps get in `env`:

```yaml
          ORGANIZATION: ${{ vars.PLAY_SIGNING_ORGANIZATION }}
          ORGANIZATION_DOMAIN: ${{ vars.PLAY_SIGNING_ORGANIZATION_DOMAIN }}
          ORG_LOG_SINK_WRITER: ${{ vars.PLAY_SIGNING_ORG_LOG_SINK_WRITER }}
```

Only the step *Check the Google Cloud setup* gets the two secrets, after its other `env` entries:

```yaml
          # The two secrets go to tofu only; check.py checks that they are set and prints neither
          # (play-signing-organisation M23, M24, M28).
          TF_VAR_alert_email: ${{ secrets.PLAY_SIGNING_ALERT_EMAIL }}
          TF_VAR_reviewer_token_creators: ${{ secrets.PLAY_SIGNING_REVIEWER_TOKEN_CREATORS }}
```

`run_plan` already passes the step's environment (without `AUTH_TOKEN`) to `tofu`, so the two values reach it
without passing through `check.py`'s own variables. `check.py` reads neither value beyond checking that it is set;
its rows of §7.4 compare members with `PLAY_SIGNING_ORGANIZATION_DOMAIN`. OpenTofu parses
`TF_VAR_reviewer_token_creators` as a list. No other step, output or file gets them (M24). The settings step
does not get them, so they are in one step only; their presence is checked in the check step (§7.2).

The header comment's sentence "It changes nothing and has no secret and no service account: GitHub's OIDC token is
exchanged through the pool github-check, whose provider admits only this workflow file on main and whose only role
holds read permissions." becomes: "It changes nothing, has no static credential in a GitHub secret and no service account:
GitHub's OIDC token is exchanged through the pool github-check, whose provider admits only this workflow file on main
and whose only role holds read permissions. Its only secrets are the alert address and the reviewer's token creators,
addresses and no credentials, which only the step Check the Google Cloud setup gets, for tofu (play-signing-organisation
M23, M28, M31)."

### 7.2 Inputs

- **`PLAY_SIGNING_ORGANIZATION`** (repository variable, optional): empty or `[0-9]{1,20}`. Malformed:
  `The repository variable PLAY_SIGNING_ORGANIZATION is not an organisation id: ‹value›. Set it to the organisation's number, as gcloud organizations list shows it, or delete it for a project without an organisation.`
  (a problem of *Check the settings*, like the others). It is not a plan input.
- **`PLAY_SIGNING_ORGANIZATION_DOMAIN`** (repository variable, required, M29): an entry of `VARIABLES`,
  `"ORGANIZATION_DOMAIN": ("PLAY_SIGNING_ORGANIZATION_DOMAIN", "a domain in lower case", "organization_domain")`,
  with the pattern `[a-z0-9]([a-z0-9-]*[a-z0-9])?(\.[a-z0-9]([a-z0-9-]*[a-z0-9])?)+` (the variable's rule of §4.3).
  Unset or malformed gives the existing messages, `The repository variable PLAY_SIGNING_ORGANIZATION_DOMAIN is not set. …`
  and `The repository variable PLAY_SIGNING_ORGANIZATION_DOMAIN is not a domain in lower case: ‹value›. Set it to the output organization_domain of the configuration.`
  It is the plan's `TF_VAR_organization_domain`.
- *Removed by amendment 2 (§18.4):* **`PLAY_SIGNING_ORG_LOG_SINK_WRITER`** (repository variable, optional, M29): empty or
  `serviceAccount:[a-z0-9-]+@gcp-sa-logging\.iam\.gserviceaccount\.com`. Malformed:
  `The repository variable PLAY_SIGNING_ORG_LOG_SINK_WRITER is not the writer identity of a log sink: ‹value›. Set it to the output org_log_sink_writer of the configuration, or delete it while the organisation's log sink does not exist.`
  It is the plan's `TF_VAR_org_log_sink_writer` (empty when unset, like the variable's default). It is not a secret
  (M29), so the message may show it, as check-play-signing M5 allows for the other variables.
- **The two secrets** reach `tofu` as `TF_VAR_alert_email` and `TF_VAR_reviewer_token_creators` from the step's environment
  (§7.1). Before `tofu init`, `run_plan` checks that each is set, in this order, and on the first failure returns it
  as the reason of the row *No changes pending (`tofu plan`)*; the plan does not run, the other rows do:
  - `TF_VAR_alert_email` empty: `the repository secret PLAY_SIGNING_ALERT_EMAIL is not set, so the plan did not run: set it as TECHNICAL.md, Checking the Google Cloud setup, says`
  - `TF_VAR_reviewer_token_creators` empty: `the repository secret PLAY_SIGNING_REVIEWER_TOKEN_CREATORS is not set, so the plan did not run: set it as TECHNICAL.md, Checking the Google Cloud setup, says`

  No reason contains either value or a part of it. `check.py` does not check their form: a value that fails a
  variable's rule (not one address; not a JSON list, an empty list, a member other than `user:`, or an address outside
  `organization_domain`) is refused by the
  variable's validation, whose message names no value (§4.3), and both variables are `sensitive`, so the tail of the
  existing reason `tofu plan failed (exit 1): ‹tail›` shows `(sensitive value)` where a value would be (M28, T16).
  A Google API error quoted in that tail could name one token creator (M30).
- **What GitHub masks.** GitHub masks each secret's value as stored, in the log and in a step's `env:` display
  (M28: "Verbatim inputs from GitHub are masked by github, tofu output is masked by tofu."). The list secret is masked
  as its whole text; a single member of it, or a value that Google returns in another case, is not the masked text.
  The design does not depend on the mask: `check.py` prints no member's address (§7.4) and neither value, the plan
  shows both variables as `(sensitive value)`, the plan's text stays in its file on the runner, `tofu show -json`'s
  output is parsed and never printed, and the pending list holds only addresses and actions. Whether GitHub also
  masks a secret in the job summary is checked by 480 and 485 (§11); the summary does not hold either value anyway.
  `::add-mask::` lines are allowed (M24, MAY); *proposal (T8):* the check prints none.
- **A changed address is drift.** When the channel's address is changed outside OpenTofu (in the console), the
  check's plan, with the address of the secret, plans that update: the row *No changes pending (`tofu plan`)* fails
  with `1 changes pending: …` and the line `google_monitoring_notification_channel.email: update`, without the address
  (check 485). The same line, or `google_service_account_iam_policy.reviewer: update`, shows when `terraform.tfvars`
  and the secret differ: whoever changes `alert_email` or `reviewer_token_creators` changes the secret too (§8.1).

### 7.3 Settings

`read_settings` accepts `ORGANIZATION`, `ORGANIZATION_DOMAIN` and `ORG_LOG_SINK_WRITER` as above and puts
`organization_domain` and `org_log_sink_writer` (`""` when unset) into the values that `run_plan` passes as
`TF_VAR_…`; the other rules are unchanged. It does not read the two secrets.

### 7.4 Rows

Twelve rows, in this order: `The settings`, `No changes pending (`tofu plan`)`, `The project's organisation`, `The
HSM key`, `The keys of the key ring`, `The key ring's policy`, `The key's policy`, `The project's policy`, `Only the
reviewer's service account`, `The signing pool `play-signing``, `The check pool `github-check``, `The check's own
rights`. The row `No service account` no longer exists.

**The project's organisation** (`GET cloudresourcemanager v1 projects/‹id›`, field `parent`; one call, already
permitted):

| Case | Reason, or the detail when it passes |
|---|---|
| set, parent the organisation | detail ``in the organisation `‹id›` `` |
| set, parent another organisation | `the project lies in the organisation ‹actual›, not in ‹expected›` |
| set, parent a folder | `the project lies in the folder ‹id›, not directly in the organisation ‹expected›` |
| set, no parent | `the project lies in no organisation, not in ‹expected›` |
| unset, no parent | detail `in no organisation` |
| unset, a parent | `the project lies in the ‹type› ‹id›, but PLAY_SIGNING_ORGANIZATION is not set: set it to the organisation's id` |

**The project's policy** (amendment 2, §18.4: no log sink writer any more) keeps its rules and allows in addition, each counted: the reviewer account with exactly the
four roles of §4.2; `service-‹number›@gcp-sa-monitoring-notification.iam.gserviceaccount.com` with
`roles/monitoring.notificationServiceAgent` and `service-‹number›@gcp-sa-logging.iam.gserviceaccount.com` with
`roles/logging.serviceAgent` (each may be absent); at most one member matching
`serviceAccount:[a-z0-9-]+@gcp-sa-logging.iam.gserviceaccount.com` with `roles/logging.logWriter`. The one owner
must be a `user:` whose address, in lower case, ends in `@‹organization_domain›` (from
`PLAY_SIGNING_ORGANIZATION_DOMAIN`; when the settings fail, no row requests anything, §9). New reasons:
- `the reviewer's service account lacks the role ‹role›`
- `the reviewer's service account holds the role ‹role›, which is not one of its four roles` (instead of the generic
  service-account reason for it)
- `the project has ‹n› log sink writers, not at most one`
- `the project's owner is not an account of the organisation's domain`

Detail: ``one owner (a user account of the organisation's domain), ‹n› service agents, `playSigningChecker` for the check pool, the reviewer's four roles, ‹m› log sink writers; KMS audit logs DATA_READ, DATA_WRITE``.

**Only the reviewer's service account** (`GET iam v1 projects/‹id›/serviceAccounts`; `GET …/serviceAccounts/‹email›/keys?keyTypes=USER_MANAGED`; `POST …/serviceAccounts/‹email›:getIamPolicy` with `options.requestedPolicyVersion` 3), `‹email›` = `play-signing-reviewer@‹project_id›.iam.gserviceaccount.com`:
- `the project has ‹n› service accounts, not only ‹email›: ‹list of addresses›`
- `the project has no service account ‹email›`
- `the service account ‹email› is disabled`
- `the service account ‹email› has ‹n› user-managed keys`
- `the service account ‹email› has a binding for the role ‹role›, not only roles/iam.serviceAccountTokenCreator`
- `a binding on the service account ‹email› is conditional`
- `the service account ‹email› has no token creator`
- `a token creator of ‹email› is a member of type ‹type›, not a user`
- `a token creator of ‹email› is not an account of the organisation's domain`

If the list does not contain ‹email›, the reason is `the project has no service account ‹email›` (and, when other
accounts exist, also `the project has ‹n› service accounts, not only ‹email›: ‹list of addresses›`), and the keys and
policy requests are not made.

Detail: ``only `‹email›`: enabled, no key, tokens only for accounts of the organisation's domain``. The domain
comparison lowers the member's address first and uses `PLAY_SIGNING_ORGANIZATION_DOMAIN`. Which members exactly hold
the role is the plan's comparison with the secret. No member's address is printed.

**The check's own rights** asks in addition on `iam v1 projects/-/serviceAccounts/‹email›:testIamPermissions` for
`iam.serviceAccounts.getAccessToken`, `iam.serviceAccounts.signBlob`, `iam.serviceAccounts.signJwt`,
`iam.serviceAccounts.actAs`, `iam.serviceAccounts.setIamPolicy`, `iam.serviceAccounts.update`,
`iam.serviceAccounts.delete`, `iam.serviceAccountKeys.create`; and the project's list gains
`monitoring.alertPolicies.create`, `monitoring.alertPolicies.update`, `monitoring.alertPolicies.delete`,
`monitoring.notificationChannels.create`, `monitoring.notificationChannels.update`,
`monitoring.notificationChannels.delete`, `logging.sinks.create`, `logging.sinks.update`, `logging.sinks.delete`,
`logging.exclusions.create`. Reason format unchanged (`the check's identity holds ‹permission›`).

### 7.5 The role

`playSigningChecker` gains `monitoring.alertPolicies.get` and `monitoring.notificationChannels.get` (the
plan's refresh of the alert policies and the channel, which reads each by its name), `iam.serviceAccounts.get`,
`iam.serviceAccounts.getIamPolicy` (the plan and the row) and `iam.serviceAccountKeys.list` (the row): 24
permissions, all read permissions in check-play-signing T3's sense. Amendment 1 added `logging.sinks.get` (25
permissions, §17.4, T21); amendment 2 removes it again (24 permissions, §18.4, T25). Its comment gains: "The reviewer's account and
the alerts add the reads their plan and rows need (play-signing-organisation M19)."

### 7.6 Other messages

`The repository variable ‹NAME› is not set. …` applies to the six required variables only (the five of today and
`PLAY_SIGNING_ORGANIZATION_DOMAIN`); the summary's heading,
counts and annotation are unchanged (`failed, ‹n› of 12 checks`). All other messages of check-play-signing stay.

## 8. Documentation

### 8.1 TECHNICAL.md

`‹…›` in the text below is literal (placeholders of the document). This section is the text of the original change,
which `main` holds since e66ebdd; amendment 1 changes some of it, and §17.6 gives each change; amendment 2 changes
more, and §18.5 gives each change.

**Under *Signing with the Cloud HSM key*,** the bullet that starts "**The configuration grants the signing right to
no person**" becomes:

> - **The configuration grants the signing right to no person, but the project's owner can sign.** The basic role
>   *Owner* includes `cloudkms.cryptoKeyVersions.useToSign` on every key of the project and the right to change the
>   key ring's IAM policy, so the owner can also grant the signing right to anyone. The basic role *Editor* cannot
>   sign. The owner is an account of the project's organisation that does nothing else (see [The
>   organisation](#the-organisation)); the organisation's super admin can grant itself any role and so can sign too.
>   The Google account that owns the Play developer account holds no role in Google Cloud. Each signature by anyone
>   but the signing workflow sends an alert (see [Alerts](#alerts)).

The bullet "**The check can only read.**" gains at its end: "The reviewer's service account can only read too, and
has no key (see [Reviewer access](#reviewer-access))." The bullet "**Each signature is in the audit log,**" gains at
its end: "The alerts mail each signature and each change (see [Alerts](#alerts))."

**Under *One-time setup*,** the introduction's sentences from "the custom roles `playUploadSigner`" to the end of
the paragraph become: "the custom roles `playUploadSigner`, bound on the key ring to the signing pool's identity, and
`playSigningChecker`, bound on the project to the check pool's identity, the data-access audit logs of Cloud KMS, the
reviewer's service account `play-signing-reviewer` with four predefined read roles and without a key (see [Reviewer
access](#reviewer-access)), and an e-mail notification channel with three alert policies (see [Alerts](#alerts)). It
creates no other service account. Its state lies in the bucket from the first `apply` on."

Step 1 becomes:

> 1. **Create the project in the organisation and link billing.** *(organisation)* After step 1 of [The
>    organisation](#the-organisation): in the Google Cloud console, signed in as the owner account, create the project under the organisation and link the
>    organisation's billing account. The owner account becomes the project's owner. A fork without an organisation
>    creates the project with a Google account of its own, which becomes the owner, and leaves out the steps marked
>    *(organisation)*. An existing project moves as [Moving a project into an
>    organisation](#moving-a-project-into-an-organisation) says.

Step 3 gains after the sentence on `github_repository_id`: "`alert_email`, the address the alerts go to (it stays in
this file, the state and the repository secret of step 8 only); `organization_domain`, the organisation's domain
(without an organisation, the domain of the owner's account); `reviewer_token_creators`, the members that may create tokens for the
reviewer's account, as `user:` members of `organization_domain`, for example `["user:‹owner account›"]` (it stays in
this file, the state and the repository secret of step 8 only). `org_log_sink_writer`
stays empty until the organisation's log sink exists."

Step 4's text from "With the project's owner:" to the paragraph that ends "without an import." becomes:

> With the owner account:
>
> ```sh
> gcloud auth login ‹owner account›
> gcloud services enable serviceusage.googleapis.com cloudresourcemanager.googleapis.com --project ‹project_id›
> gcloud storage buckets create gs://‹state_bucket› --project ‹project_id› \
>   --location ‹state_bucket_location› --uniform-bucket-level-access --public-access-prevention
> export GOOGLE_OAUTH_ACCESS_TOKEN="$(gcloud auth print-access-token)"
> ```
>
> The bucket command has no versioning flag; the first `apply` turns versioning on. If it reports that the Cloud
> Storage API is off, run `gcloud services enable storage.googleapis.com --project ‹project_id›` and repeat it; the
> configuration then takes that API over without an import.
>
> **OpenTofu's credentials.** The last command gives OpenTofu (and Terraform) the owner account's access token,
> which the Google provider and the state backend read from `GOOGLE_OAUTH_ACCESS_TOKEN`. It is the preferred way:
> one sign-in, no second stored credential, and the token ends after one hour by itself. Set it in each new shell
> and again after an hour: `gcloud auth login ‹owner account›`, then the `export` above. A run that takes longer
> than the token's hour fails partway; the state keeps what was done, and the next `apply` continues. Afterwards,
> `unset GOOGLE_OAUTH_ACCESS_TOKEN`.
>
> *Option:* application-default credentials, a second stored credential that both tools find by themselves:
> `gcloud auth application-default login`, then, after the two APIs are enabled (setting it checks the right to use
> the project's services), `gcloud auth application-default set-quota-project ‹project_id›`; afterwards
> `gcloud auth application-default revoke`. With the organisation's session control both ways need a new sign-in
> with the security key after one hour; without it, application-default credentials stay valid until they are
> revoked.

In step 4, "A change of the configuration is applied from its branch before the merge: pull the branch, `init`,
`apply`; then merge it and start `check-play-signing` on `main`." becomes: "A change of the configuration is applied
from its branch before the merge. First read the diff of `infra/play-signing/` against `main`, including
`.terraform.lock.hcl`: a new provider, a module, an `external` data source or a `local-exec` runs code on your
computer with your credentials. Then pull the branch, `init`, `plan`, read the plan, `apply`; merge it and start
`check-play-signing` on `main`, which shows that Google Cloud matches `main`."

Under "**When `init` or `apply` fails.**" two sentences are added at the end: "With the access token, HTTP 401 or
`invalid_grant` after an hour means the token or the session ended: sign in again, set the token again and repeat.
A provider error that asks for a quota project: `export GOOGLE_BILLING_PROJECT=‹project_id› USER_PROJECT_OVERRIDE=true`
and repeat."

Step 8 becomes:

> 8. **Optional: the check.** Set the repository variables (*Settings › Secrets and variables › Actions ›
>    Variables*) `PLAY_SIGNING_CHECK_PROVIDER`, `PLAY_SIGNING_STATE_BUCKET` and `PLAY_SIGNING_ORGANIZATION_DOMAIN`
>    from the outputs `check_workload_identity_provider`, `state_bucket` and `organization_domain`;
>    `PLAY_SIGNING_ORGANIZATION` to `‹org_id›` *(organisation)*; and, once the organisation's log sink exists,
>    `PLAY_SIGNING_ORG_LOG_SINK_WRITER` from the output `org_log_sink_writer` *(organisation)*. Set the repository
>    secrets (*Settings › Secrets and variables › Actions › Secrets*) `PLAY_SIGNING_ALERT_EMAIL` to the value of
>    `alert_email` and `PLAY_SIGNING_REVIEWER_TOKEN_CREATORS` to the value of `reviewer_token_creators` as a JSON list
>    on one line, for example `["user:‹owner account›"]`. They are secrets because GitHub masks a secret's value in
>    the log, and the log can be read by any signed-in GitHub account in a public repository; a variable is not
>    masked. They are addresses, not credentials. When you change `alert_email` or `reviewer_token_creators` in
>    `terraform.tfvars`, change the secret
>    too. Write `PLAY_SIGNING_ALERT_EMAIL` in exactly the case of `alert_email` in `terraform.tfvars`: the configuration
>    uses the address as it is, so another case shows as drift. A fork sets its own. Then start `check-play-signing` on `main` (see [Checking the Google Cloud
>    setup](#checking-the-google-cloud-setup)).

**New subsections** after *One-time setup*'s last paragraph ("**Protection.** …"), before *Checking the Google Cloud
setup*:

> #### The organisation
>
> Upstream's project lies in a Cloud Identity Free organisation of its own, which holds the project, its owner,
> its billing account and the audit log of its changes. Its accounts are the super admin, used only for the
> organisation's settings, and the owner account, which owns the project and nothing else; both sign in with
> security keys or passkeys. The Google account that owns the Play developer account holds no role in Google Cloud.
>
> - **Session control.** *Admin console › Security › Access and data control › Google Cloud session control*, on the
>   top-level unit: *Require reauthentication* every 1 hour with *Security key*, trusted apps not exempt. After at
>   most an hour, `gcloud`, the application-default credentials and the Cloud console need a new sign-in with the
>   key. `gcloud`'s own prompt in the terminal does not accept the key; sign in again with
>   `gcloud auth login ‹owner account›`.
> - **Sign-in.** A Chrome profile for the owner account only, and a `gcloud` configuration of its own:
>   `gcloud config configurations create play-signing`, `gcloud auth login ‹owner account›`,
>   `gcloud config set project ‹project_id›`. `gcloud auth revoke` ends the login and every access token printed from
>   it.
> - **Billing.** The organisation's own billing account pays for the project; its payments profile belongs to the
>   super admin. The owner account has *Billing Account User* on it, to link the project.
> - **No creator roles for the domain.** Google grants the whole domain *Project Creator* and *Billing Account
>   Creator* when it creates an organisation; this organisation grants neither. The super admin grants a role when
>   it is needed.
> - **No service-account keys.** The organisation policies `iam.disableServiceAccountKeyCreation` and
>   `iam.disableServiceAccountKeyUpload` are enforced.
> - **Changes of the organisation are alerted.** An organisation log sink routes the organisation's Admin Activity
>   audit log into the project, where the alert *Change in the Play signing project* sees it.
>
> The super admin's steps *(organisation)*, once, in this order (`‹org_id›` is the number `gcloud organizations list`
> prints):
>
> 0. **Organization Administrator.** `gcloud organizations get-iam-policy ‹org_id›` shows
>    `roles/resourcemanager.organizationAdmin` for `user:‹super admin›`. If it does not, grant it to the super admin
>    in the Cloud console, *IAM & Admin › IAM*, with the organisation selected (a super admin may grant it to
>    itself), then continue.
> 1. **The billing account.** *Billing › Create account* in the Cloud console, in the organisation. Then
>    `gcloud billing accounts add-iam-policy-binding ‹billing_account› --member=user:‹owner account› --role=roles/billing.user`.
> 2. **The project,** by the owner account: step 1 of the one-time setup, or the move.
> 3. **Temporary roles** for the next steps: `gcloud organizations add-iam-policy-binding ‹org_id›
>    --member=user:‹super admin› --role=roles/orgpolicy.policyAdmin`, and the same with
>    `--role=roles/logging.configWriter`.
> 4. **No service-account keys.** `gcloud org-policies describe iam.disableServiceAccountKeyCreation
>    --organization=‹org_id› --effective`, and the same for `iam.disableServiceAccountKeyUpload`. For each that does
>    not show `enforce: true`: `gcloud resource-manager org-policies enable-enforce ‹constraint› --organization=‹org_id›`.
> 5. **The log sink.** `gcloud logging sinks create play-signing-org-activity
>    logging.googleapis.com/projects/‹project_id› --organization=‹org_id›
>    --log-filter='log_id("cloudaudit.googleapis.com/activity")'`. It prints the sink's writer identity,
>    `serviceAccount:…@gcp-sa-logging.iam.gserviceaccount.com`; the owner account writes it into
>    `org_log_sink_writer` and runs `apply`, which lets the sink write into the project.
> 6. **The reviewer's organisation roles,** once the first `apply` has created the account:
>    `gcloud organizations add-iam-policy-binding ‹org_id›
>    --member=serviceAccount:play-signing-reviewer@‹project_id›.iam.gserviceaccount.com --role=roles/iam.securityReviewer`,
>    and the same with `--role=roles/orgpolicy.policyViewer`.
> 7. **No creator roles for the domain,** once the project is in the organisation:
>    `gcloud organizations remove-iam-policy-binding ‹org_id› --member=domain:‹domain› --role=roles/resourcemanager.projectCreator`,
>    and the same with `--role=roles/billing.creator`. If `gcloud` answers that the binding is not found, the domain
>    never held that role; continue.
> 8. **The temporary roles removed:** the commands of step 3 with `remove-iam-policy-binding`, and, if it was granted
>    during a move, the same for `--member=user:‹owner account› --role=roles/resourcemanager.projectCreator`.
>
> For a new project: steps 0–2, then the one-time setup up to its first `apply`, then steps 3–8, with the `apply` of
> step 5.
>
> From step 5 on, each of these steps sends a mail of *Change in the Play signing project*.
>
> #### Moving a project into an organisation
>
> A project created with a personal Google account moves into the organisation with its key, its pools and its
> state; nothing is created anew, and signing keeps working. In this order (‹personal account› is the account that
> created the project):
>
> 1. **(super admin)** Steps 0 and 1 of [The organisation](#the-organisation): *Organization Administrator*, the
>    billing account, and *Billing Account User* for the owner account.
> 2. **(personal account)** *IAM & Admin › IAM › Grant access* in the project: the owner account, role *Owner*.
>    Google mails it an invitation.
> 3. **(owner account)** Accept the invitation.
> 4. **(owner account)** `gcloud billing projects link ‹project_id› --billing-account=‹billing_account›`.
> 5. **(owner account)** *IAM & Admin › IAM*: remove every role of the personal account. `gcloud projects
>    get-iam-policy ‹project_id›` then names only the owner account as a user.
> 6. **(owner account)** *IAM & Admin › Settings › Migrate*, to the organisation. `gcloud projects describe
>    ‹project_id› --format='value(parent)'` then shows the organisation.
> 7. **(owner account)** The new variables into `terraform.tfvars` (step 3 of the one-time setup), then `init`,
>    `plan`, `apply`.
> 8. **(super admin, then owner account)** Steps 3–5 of [The organisation](#the-organisation); then the owner
>    account sets `org_log_sink_writer` and runs `apply`.
> 9. **(super admin)** Make a change of the organisation:
>    `gcloud organizations add-iam-policy-binding ‹org_id› --member=user:‹owner account› --role=roles/browser`, then
>    the same with `remove-iam-policy-binding`. Once it has sent a mail *Change in the Play signing project* (within
>    15 minutes), steps 6–8 of [The organisation](#the-organisation). If no such mail arrives, stop here: the alert
>    does not see the organisation's changes.
> 10. Set the repository variables and secrets (step 8 of the one-time setup), merge the change and start
>     `check-play-signing` on `main`.
> 11. **(personal account)** *Billing › Account management* of the old billing account: *Close billing account*,
>     once it lists no project.
>
> #### Alerts
>
> Three alert policies of Cloud Monitoring mail `alert_email` through the notification channel *Play signing
> alerts*. Each watches the project's audit logs as they arrive and mails at most once in 5 minutes per alert
> policy; further matches in that time are in the incident and the audit log.
>
> | Alert policy | Mails when |
> |---|---|
> | *Play upload key used by the signing workflow* | `AsymmetricSign` by the signing pool's identity: a release or certificate run of `prepare-play-hsm`. A mail you did not expect means a run you did not approve. |
> | *Play upload key used outside the signing workflow* | `AsymmetricSign` by any other principal: the owner, the super admin after granting itself a role, or anyone else. |
> | *Change in the Play signing project* | Any entry of the Admin Activity audit log of the project or, through the organisation's log sink, of the organisation: a change of an IAM policy, the audit configuration, a pool or provider, a role, a key or key version, a service account, an alert policy or the channel, a log sink, an organisation policy, or the project's place. An `apply` that changes something sends one too. |
>
> The address is the variable `alert_email`, which lies only in `terraform.tfvars`, the state and the repository
> secret `PLAY_SIGNING_ALERT_EMAIL`. It is `sensitive`, so `plan` shows it as `(sensitive value)`; this hides it only
> in OpenTofu's display: `tofu show -json` and the state contain it in plain text. Share a plan's text, never its
> JSON. A changed address of the channel is drift that `tofu plan` and `check-play-signing` show.
>
> The mails name the principal. Cloud Monitoring bills log-based alert policies per condition and month; read the
> current price on Google's *Google Cloud Observability pricing* page before the first `apply`. A disabled or deleted
> alert policy or a changed channel is drift that `tofu plan` and `check-play-signing` show; the change itself mails
> *Change in the Play signing project* first.
>
> #### Reviewer access
>
> A reviewer can read the Google Cloud setup, without any right to sign or change, through the service account
> `play-signing-reviewer` of the project. It has no key. Only the members of `reviewer_token_creators`, all user
> accounts of the organisation, can create its access tokens, and each token is valid for one hour.
>
> | Where | Role | What the reviewer reads with it |
> |---|---|---|
> | project | *Security Reviewer* (`roles/iam.securityReviewer`) | the IAM policies of the project, the key ring, the key and the reviewer's account; the custom roles; the Workload Identity pools and providers |
> | project | *Cloud KMS Viewer* (`roles/cloudkms.viewer`) | the key ring, the key and its versions |
> | project | *Private Logs Viewer* (`roles/logging.privateLogViewer`) | the audit logs, including the data-access logs of Cloud KMS |
> | project | *Monitoring Viewer* (`roles/monitoring.viewer`) | the alert policies and the notification channel |
> | organisation | *Security Reviewer* | the organisation's IAM policy |
> | organisation | *Organization Policy Viewer* (`roles/orgpolicy.policyViewer`) | the organisation policies |
>
> The project roles include `resourcemanager.projects.get`, which also shows the project's billing link.
>
> **A token,** signed in as a token creator:
>
> ```sh
> gcloud auth print-access-token --impersonate-service-account=play-signing-reviewer@‹project_id›.iam.gserviceaccount.com
> ```
>
> Hand it to the reviewer over a channel that only the reviewer reads. The reviewer sends it as
> `Authorization: Bearer ‹token›` to Google's REST APIs, or uses it with `gcloud --access-token-file=‹file›`. It ends
> after one hour. To stop all access at once, disable the account:
> `gcloud iam service-accounts disable play-signing-reviewer@‹project_id›.iam.gserviceaccount.com`; the check's row
> *Only the reviewer's service account* then fails until `gcloud iam service-accounts enable …` turns it on again.
> To stop further tokens of one member, remove it from `reviewer_token_creators` and from the secret, and `apply`.
>
> The configuration sets the account's IAM policy to exactly the token creators: a member added by hand shows in
> `tofu plan` and in the check's row *Only the reviewer's service account*. `reviewer_token_creators` is `sensitive`
> and lies only in `terraform.tfvars`, the state and the repository secret `PLAY_SIGNING_REVIEWER_TOKEN_CREATORS`.

**Under *Checking the Google Cloud setup*:**
- "It changes nothing, has no secret, no service account and no environment, and can only read." becomes: "It
  changes nothing, has no service account and no environment, and can only read. Its only secrets are
  `PLAY_SIGNING_ALERT_EMAIL` and `PLAY_SIGNING_REVIEWER_TOKEN_CREATORS`, which only its step *Check the Google Cloud
  setup* gets, for `tofu plan`."
- "Set the repository variables first (step 8 of the one-time setup): `PLAY_SIGNING_CHECK_PROVIDER` (output
  `check_workload_identity_provider`) and `PLAY_SIGNING_STATE_BUCKET` (output `state_bucket`)." becomes: "Set the
  repository variables and secrets first (step 8 of the one-time setup): `PLAY_SIGNING_CHECK_PROVIDER` (output
  `check_workload_identity_provider`), `PLAY_SIGNING_STATE_BUCKET` (output `state_bucket`) and
  `PLAY_SIGNING_ORGANIZATION_DOMAIN` (output `organization_domain`); with an organisation also
  `PLAY_SIGNING_ORGANIZATION` and, once the organisation's log sink exists, `PLAY_SIGNING_ORG_LOG_SINK_WRITER` (output
  `org_log_sink_writer`); and the secrets `PLAY_SIGNING_ALERT_EMAIL` and `PLAY_SIGNING_REVIEWER_TOKEN_CREATORS`."
- "The federated identity has the custom role `playSigningChecker` on the project and nothing else: 19 read
  permissions (…)" lists 24 permissions: the 19 as today, then `monitoring.alertPolicies.get`,
  `monitoring.notificationChannels.get`, `iam.serviceAccounts.get`, `iam.serviceAccounts.getIamPolicy` and `iam.serviceAccountKeys.list`. After "so `tofu
  plan` works;" is added: "the values of `alert_email` and `reviewer_token_creators` come from the two secrets,
  which GitHub masks in the log, and the plan shows them as `(sensitive value)`;".
- The table's rows: after *No changes pending*, the new row "| The project's organisation | The project lies
  directly in the organisation `PLAY_SIGNING_ORGANIZATION`, or in none when the variable is not set. |"; the row
  *The project's policy* becomes "| The project's policy | Roles go only to the owner (a user account of
  the organisation's domain), to Google's service agents of the project (`service-‹number›@gcp-sa-cloudkms.iam.gserviceaccount.com` with `roles/cloudkms.serviceAgent`, `‹number›@cloudservices.gserviceaccount.com` with `roles/editor`, `service-‹number›@gcp-sa-monitoring-notification.iam.gserviceaccount.com` with `roles/monitoring.notificationServiceAgent` and `service-‹number›@gcp-sa-logging.iam.gserviceaccount.com` with `roles/logging.serviceAgent`, each may be absent), to the check pool's identity with `playSigningChecker`, to the reviewer's account with exactly its four roles and to at most one log sink writer with `roles/logging.logWriter`; no binding has a condition; Cloud KMS logs `DATA_READ` and `DATA_WRITE` without exempted members. |"; the row *No service account* becomes "| Only the reviewer's service account | The project's only service account is `play-signing-reviewer`, enabled and without a user-managed key; its IAM policy grants only `roles/iam.serviceAccountTokenCreator`, without a condition, only to user accounts of the organisation's domain; the plan compares them with `PLAY_SIGNING_REVIEWER_TOKEN_CREATORS`. |"; the row *The check's own rights* becomes "| The check's own rights | `testIamPermissions` shows that the check's identity holds none of a list of signing and write permissions, on the key, the key ring, the project and the reviewer's account. |".
- "**What `plan` cannot see**": "a service account" becomes "a second service account or a key of the reviewer's
  account", and "the project's owner binding" becomes "the project's owner binding or its place in the organisation".
- "**When it fails.**" gains after the item on "The repository variable ‹NAME› is not ‹what›":
  "- **"The repository variable PLAY_SIGNING_ORGANIZATION is not an organisation id: …"** Set it to the number that
  `gcloud organizations list` prints, or delete it for a project without an organisation." and after the item on
  "‹n› changes pending":
  "- **"the repository secret PLAY_SIGNING_ALERT_EMAIL is not set"**, or **"the repository secret
  PLAY_SIGNING_REVIEWER_TOKEN_CREATORS is not set"**: set the secret as step 8 of the one-time setup says, then start the check again." and
  "- **"1 changes pending" with `google_monitoring_notification_channel.email: update` or
  `google_service_account_iam_policy.reviewer: update`**: the channel's address or the reviewer account's token creators
  differ from the secret. If you changed `terraform.tfvars`, set the secret to the same value; otherwise someone changed the channel
  or the account's policy outside OpenTofu: read the entry in the Logs Explorer, then `apply`."

**The *Specs* table** gains the row: "| — | The Play signing project in its own Google Cloud organisation, with
alerts and reviewer access | `play-signing-organisation` |".

The workflows overview paragraph (the one that says "The workflow `check-play-signing.yml` (spec
`check-play-signing`)") names the specs `check-play-signing`, `play-signing-organisation`, and its text from "checks
the Google Cloud setup" to the closing parenthesis' link becomes: "checks the Google Cloud setup of the Play upload
signing, without static credentials in GitHub secrets and without a right to sign or change anything; its two secrets
hold only addresses (the alert address and the reviewer's token creators), for `tofu plan` (see [Checking the Google
Cloud setup](#checking-the-google-cloud-setup))." (M31)

**FORKING.md.** In §7, "Optionally, set `PLAY_SIGNING_CHECK_PROVIDER` and `PLAY_SIGNING_STATE_BUCKET` and start
`check-play-signing` on `main` to check your Google Cloud setup (see [Checking the Google Cloud
setup](TECHNICAL.md#checking-the-google-cloud-setup)); a fork that never starts it needs neither." becomes
"Optionally, set the repository variables and secrets that step 8 of the one-time setup names and start
`check-play-signing` on `main` to check your Google Cloud setup (see [Checking the Google Cloud
setup](TECHNICAL.md#checking-the-google-cloud-setup)); a fork that never starts it needs none of them." (M32)

### 8.2 TESTS.md

Appended to *Checks*, each ⬜. Checks 473–485 have the status line "*Not run yet (by the maintainer, during the move).*",
check 486 the status line "*Not run yet (by the maintainer, before the first push and before the merge).*":

473. ⬜ **The project in the organisation** — after steps 1–6 of *Moving a project into an organisation* (TECHNICAL.md): `gcloud projects describe ‹project_id› --format='value(parent)'` shows the organisation; `gcloud billing projects describe ‹project_id›` shows the organisation's billing account with `billingEnabled: true`; `gcloud projects get-iam-policy ‹project_id›` grants `roles/owner` only to the owner account and names no member of the personal account; a run of `prepare-play-hsm` on a branch `diagnostic/‹topic›` signs with the upload certificate of `PLAY_UPLOAD_HSM_CERTIFICATE` (SHA-256 as in the summary of `sign` of check 471); the bundle is not uploaded.
474. ⬜ **The configuration after the move** — on the change's branch, after reading the diff of `infra/play-signing/` and `.terraform.lock.hcl`: the plan shows 15 to add, 1 to change (`playSigningChecker`), 0 to destroy, the channel's `email_address` and the reviewer account's `policy_data` as `(sensitive value)`, and neither the alert address nor a token creator's address in any line; after `apply` a second plan shows no changes; with another address in `alert_email`, the plan shows `~ email_address = (sensitive value)` and 1 to change and neither address appears in the plan's output, then `alert_email` is restored without an `apply`; after the log sink and `org_log_sink_writer`, the plan shows 1 to add and then none. The `apply` runs with `GOOGLE_OAUTH_ACCESS_TOKEN` from `gcloud auth print-access-token`.
475. ⬜ **The personal account holds no role** — as the super admin, `gcloud organizations get-iam-policy ‹org_id›` and `gcloud billing accounts get-iam-policy ‹billing_account›`, and as the owner account, `gcloud projects get-iam-policy ‹project_id›`, name no member of the personal account; the old billing account is closed.
476. ⬜ **The organisation's settings** — `gcloud organizations get-iam-policy ‹org_id›` holds no binding for `domain:‹domain›`, no temporary role of the super admin, no `roles/resourcemanager.projectCreator` for the owner account, and for the reviewer's account exactly `roles/iam.securityReviewer` and `roles/orgpolicy.policyViewer`; `gcloud org-policies describe … --effective` shows `enforce: true` for `iam.disableServiceAccountKeyCreation` and `iam.disableServiceAccountKeyUpload`; `gcloud iam service-accounts keys create /dev/null --iam-account=play-signing-reviewer@‹project_id›.iam.gserviceaccount.com`, as the owner account, is refused by the organisation policy. If the command succeeds, the policy is not in force: at once `gcloud iam service-accounts keys list --iam-account=play-signing-reviewer@‹project_id›.iam.gserviceaccount.com --managed-by=user` and `gcloud iam service-accounts keys delete ‹key_id› --iam-account=play-signing-reviewer@‹project_id›.iam.gserviceaccount.com` for each key listed, record the check as failed, and repeat step 4 of *The organisation* before the check is run again.
477. ⬜ **Alert A** — a run of `prepare-play-hsm` that signs: a mail *Play upload key used by the signing workflow* arrives within 15 minutes and names a principal of the pool `play-signing`; no mail *Play upload key used outside the signing workflow*.
478. ⬜ **Alert B** — the owner account signs a random file: `head -c 32 /dev/urandom > /tmp/data && gcloud kms asymmetric-sign --location ‹location› --keyring play-signing --key upload --version ‹enabled version› --digest-algorithm sha256 --input-file /tmp/data --signature-file /dev/null`: a mail *Play upload key used outside the signing workflow* arrives within 15 minutes and names the owner account in one of its labels; note the time the mail was sent (the incident's *Notifications* or the mail's time). Within 1 minute of the first signature, sign a second time. Once the first mail has arrived, wait until at least 6 minutes after it was sent, then sign a third time. The second signature brings no mail of its own, and the third brings a new mail. All three are in the audit log, and the policy's incident (*Monitoring › Alerting › Incidents*) shows them, or shows the matches it holds. Record the number of mails and what the incident shows.
479. ⬜ **Alert C** — the `apply` of 474 sends a mail *Change in the Play signing project*; in step 9 of *Moving a project into an organisation* (TECHNICAL.md), after the `apply` with `org_log_sink_writer`, the super admin grants and removes `roles/browser` for the owner account at the organisation, and a mail *Change in the Play signing project* arrives within 15 minutes for the organisation's `SetIamPolicy`.
480. ⬜ **The check passes** — after the merge, with the repository variables `PLAY_SIGNING_ORGANIZATION`, `PLAY_SIGNING_ORGANIZATION_DOMAIN` and `PLAY_SIGNING_ORG_LOG_SINK_WRITER` and the repository secrets `PLAY_SIGNING_ALERT_EMAIL` and `PLAY_SIGNING_REVIEWER_TOKEN_CREATORS` set as step 8 of the one-time setup says, *Actions › check-play-signing › Run workflow* on `main`: `check` passes with the twelve rows of [Checking the Google Cloud setup](TECHNICAL.md#checking-the-google-cloud-setup); the step *Check the Google Cloud setup* shows the two `TF_VAR_…` entries of its `env` as `***`; the downloaded log and the job summary contain neither the alert address, nor a token creator's address, nor the address of another user (search the downloaded log and the summary's text for each of them).
481. ⬜ **The check's role** — `gcloud iam roles describe playSigningChecker --project ‹project_id›` lists exactly the 24 permissions of [Checking the Google Cloud setup](TECHNICAL.md#checking-the-google-cloud-setup).
482. ⬜ **The reviewer reads** — with a token from [Reviewer access](TECHNICAL.md#reviewer-access) in a shell without other credentials (`gcloud --access-token-file`): `projects get-iam-policy`, `kms keyrings get-iam-policy`, `kms keys versions list`, `iam workload-identity-pools providers describe` for both pools, `logging read` of the `AsymmetricSign` entries of 477 and 478, `monitoring policies list` (`gcloud alpha` or REST), `billing projects describe`, `organizations get-iam-policy` and `org-policies list --organization` each succeed. A refused read is recorded with its permission.
483. ⬜ **The reviewer cannot sign or change** — with the same token, `testIamPermissions` on the key, the key ring, the project and the reviewer's account lists none of the forbidden permissions of the check's row *The check's own rights*; `gcloud kms asymmetric-sign` fails with HTTP 403; after one hour the token is refused with HTTP 401.
484. ⬜ **Only the organisation creates tokens** — the personal account's `gcloud auth print-access-token --impersonate-service-account=play-signing-reviewer@‹project_id›.iam.gserviceaccount.com` is refused with `iam.serviceAccounts.getAccessToken`; a `plan` with a member of another domain in `reviewer_token_creators` fails with "reviewer_token_creators must hold at least one user: member whose address is in organization_domain, for example user:owner@example.com." and changes nothing, and its output shows no address; a `plan` with a token creator written with upper-case letters shows no changes.
485. ⬜ **A changed address is drift** *(optional)* — the owner account changes the address of the channel *Play signing alerts* in the Cloud console (*Monitoring › Alerting › Edit notification channels*) to a second address of the maintainer's, then starts `check-play-signing` on `main`: the row *No changes pending (`tofu plan`)* fails with `1 changes pending` and the line `google_monitoring_notification_channel.email: update`; the downloaded log and the job summary contain neither address. Then `apply` restores the address, and a new run passes.
486. ⬜ **No address in the repository** — on the pull request's branch, before its first push and again on its last commit before the merge, with one `-e` per address (the real addresses: the super admin, the owner account, every other user account (Cloud Identity) of the organisation, including each token creator, the personal account and the alert address): `git grep -n -i -F -e '‹super admin›' -e '‹owner account›' -e '‹each organisation account›' -e '‹personal account›' -e '‹alert address›'` finds nothing in the checkout, and `git log -p origin/main..HEAD | grep -n -i -F` with the same patterns finds nothing in the branch's commits. Before the first push, the maintainer tells the agent the result; the agent pushes only after he has reported that both searches find nothing (§12 M27, T17).

## 9. Error handling summary

| Operation | Failure | Recoverable? | The caller receives | Logged |
|---|---|---|---|---|
| `plan`/`apply`, variables | validation | yes, fix `terraform.tfvars` | the message of §4.3, no value | OpenTofu's output only |
| `apply`, alerts | Monitoring API refuses a filter | yes | the API's error; the state keeps the rest | OpenTofu's output |
| `apply`, IAM | organisation policy refuses a member | yes, after a decision (§3) | the API's error | OpenTofu's output |
| check, secrets | a secret empty | yes, set the secret | the plan row's reason (§7.2), without the value; the plan does not run, the other rows do | job summary, annotation |
| check, plan | the secrets differ from `terraform.tfvars` or from Google | yes, set the secret or `apply` | the plan row's `1 changes pending` with the resource's address and action only | job summary, annotation |
| check, settings | `PLAY_SIGNING_ORGANIZATION`, `PLAY_SIGNING_ORGANIZATION_DOMAIN` or `PLAY_SIGNING_ORG_LOG_SINK_WRITER` malformed, or the domain unset | yes | the message of §7.2; nothing is requested from Google | summary, annotation |
| check, rows | HTTP error | yes | the row's reason `‹METHOD› ‹URL› failed with HTTP ‹status›: …` (unchanged) | summary, one line per reason |
| reviewer token | impersonation refused | yes | `gcloud`'s 403 | — |
| super admin, organisation IAM | `gcloud organizations add-iam-policy-binding` refused (403 `setIamPolicy`) | yes, step 0 of *The organisation* | `gcloud`'s 403 | — |

## 10. Testing

### 10.1 check-test.py (unit)

*(Amendment 2, §18.9: the `ORG_LOG_SINK_WRITER` and `TF_VAR_org_log_sink_writer` cases and the sink writers of
the project-policy case are removed.)*

New and changed cases, with the fake HTTP function of today:
- *settings*: `ORGANIZATION` empty accepted; `123` accepted; `org-1` refused with the message of §7.2.
  `ORGANIZATION_DOMAIN` unset and `Example.com` each refused with their message; `ORG_LOG_SINK_WRITER` empty and
  `serviceAccount:service-org-1@gcp-sa-logging.iam.gserviceaccount.com` accepted, `user:owner@example.com` refused.
- *plan inputs*: with the settings and both secrets in the environment, the faked `tofu` receives
  `TF_VAR_organization_domain`, `TF_VAR_org_log_sink_writer` (`""` when unset), `TF_VAR_alert_email` and
  `TF_VAR_reviewer_token_creators` unchanged. `TF_VAR_alert_email` empty and `TF_VAR_reviewer_token_creators` empty each give the plan
  row's reason of §7.2 (both empty: the first), and no `tofu` call.
- *no echo*: with `TF_VAR_alert_email=alerts@example.com` and `TF_VAR_reviewer_token_creators=["user:owner@example.com"]`, a run with a
  faked `tofu show -json` that holds a pending update of `google_monitoring_notification_channel.email` and of
  `google_service_account_iam_policy.reviewer` with both values in their attributes, a run whose faked project
  policy has a second owner `user:other@example.com` and whose reviewer account has a second token creator, and a
  run with each of the secret reasons above: standard output and the summary contain the pending lines where
  pending, and none of `alerts@example.com`, `owner@example.com` and `other@example.com`; no line starts with
  `::add-mask::` (proposal T8). In the *project policy* and *reviewer account* cases, an owner and a token creator
  `user:Owner@Example.com` count as accounts of `ORGANIZATION_DOMAIN=example.com`.
- *organisation*: the six cases of §7.4.
- *project policy*: the healthy policy with the reviewer's four roles, the two optional agents and one sink writer
  passes; a missing reviewer role, a fifth reviewer role, two sink writers, a second user owner, and an owner outside
  `ORGANIZATION_DOMAIN` each give their reason; no reason contains a user's address.
- *reviewer account*: healthy passes; a second account, none, disabled, a user-managed key, a second role, a
  conditional binding, no member, a `serviceAccount:` member, a `group:` member and a user outside `ORGANIZATION_DOMAIN` each give their
  reason; two users of the domain pass. Without the account in the list, the only reason is `the project has no service account ‹email›` (with
  the list's reason when other accounts exist), and no keys or policy request is made.
- *own rights*: a granted `iam.serviceAccounts.getAccessToken` on the account is a reason.
- *summary*: twelve rows in the order of §7.4.
- *configuration*: `main.tf` contains `account_id = "play-signing-reviewer"` and exactly the four roles of
  `REVIEWER_ROLES`, and `playSigningChecker`'s permission list in `main.tf` equals `CHECKER_PERMISSIONS` of
  `check-test.py`, extended to the 24 of §7.5.

### 10.2 OpenTofu

`tofu fmt -check -recursive`, `tofu init -backend=false -lockfile=readonly` and `tofu validate` in the job
`play-signing-infra` (and locally where OpenTofu exists). The real behaviour of the alerts, the policy and the
impersonation is integration-tested only by the maintainer (checks 473–486).

### 10.3 Other

`tests/changes.sh` already runs the check's test when `main.tf` or the check's folder changes; no change. The Gradle
gate of the brief must pass unchanged.

## 11. Facts not verified from here

The agent could not reach Google's documentation or the project. Each fact is verified by the named check; if it
does not hold, the maintainer is told and decides before the next step.

| Fact | Verified by | If it does not hold |
|---|---|---|
| Log-based alerts in the project match the entries that the organisation's sink routes into the project (T14) | 479 | M14 is not met for the organisation: stop before step 10 of §3 and report; the maintainer decides. No documentation text narrows the alert's scope by itself. *Did not hold (2026-12-29):* no sink of the project stores the routed entries, and alert C saw none; the maintainer decided M34. The facts that M34's sink relies on are in §17.9. |
| *Security Reviewer* reads the pools and providers; the project roles allow `projects.getBillingInfo` | 482 | the narrowest predefined role that holds the missing permission is added (M11) |
| The principal field of a federated `AsymmetricSign` is `protoPayload.authenticationInfo.principalSubject` with the prefix of §5 | 477, 478 | the filters of A and B are corrected; until then B may mail for the workflow's signatures too (no signature is missed) |
| `GOOGLE_OAUTH_ACCESS_TOKEN` suffices for the provider and the backend without a quota project | 474 | the quota line of §8.1 applies |
| The plan of step 7 counts 15 to add and 1 to change | 474 | stop and report |
| Two matches of one alert policy within 5 minutes give one mail; a match more than 5 minutes after the policy's previous mail gives a new mail while the incident is open; `auto_close` closes an incident 30 minutes after its last match; each matching entry is shown in the policy's incident | 478 (sign, sign again within 1 minute, once more at least 6 minutes after the first mail was sent; count the mails, record what the incident shows) | the rule of §12 M14 and the *Alerts* text of §8.1 are corrected to the observed behaviour, and the maintainer decides whether M14 is met |
| The Google provider marks the channel's `labels` and the reviewer account's `policy_data` from the sensitive variables and computes no other attribute from them in plain text (OpenTofu 1.13.13's marking itself is verified, §4.5) | 474 | the plan text is not shared; the check never prints it anyway (§7.2) |
| The plan refreshes the alert policies and the channel with `.get` only, without `monitoring.alertPolicies.list` or `monitoring.notificationChannels.list` | 474 cannot show it (it runs as the owner), so the first check run, 480 | a `.list` permission is added to `playSigningChecker`, and §7.5 names the request that needs it |
| The Monitoring and Logging service agents' names of §7.4 | 480 | the row's allowed agents are corrected |
| The super admin holds *Organization Administrator* | step 0 of *The organisation* | the grant of step 0 |
| GitHub masks both secrets in the step's `env:` display and in the log, and in the job summary | 480, 485 | the check's design does not depend on it (§7.2: neither value is printed); a value found in the log or summary is a failure of M24: stop and report; the maintainer decides |

## 12. Enforcement of the MUSTs and MUST NOTs

| Decision | Enforced by | Why there |
|---|---|---|
| M2 (personal account no role) | step 5 of the move; the check's project-policy row (one owner, a user account of the organisation's domain; any other user fails); alert C on any IAM change; check 475 for the organisation and the billing account | the project is the only resource the check may read (M19: no organisation row) |
| M9 (reviewer cannot sign or change, no key) | the configuration grants only the four read roles (the project-policy row fails on a fifth); the organisation policies of M20; the reviewer row fails on a user-managed key; checks 476, 483 | the roles are data of the configuration, the key ban is the organisation's |
| M10 (only organisation identities create tokens) | the variable's validation (every member of `reviewer_token_creators` is a `user:` of `organization_domain`, in any case); the authoritative account policy (a hand-added member is drift, and the plan compares the members with the secret); the reviewer row (only `user:` members of the domain); alert C; check 484 | validation stops a wrong `apply` before Google is called; the row catches what is done outside OpenTofu |
| M12 (wording; no finding ids) | review of the diff (acceptance criterion 7) | text |
| M14 (alerts B, C, with its mail rule) | managed resources: a change is plan drift and mails C; `notification_rate_limit` 300 s, Google's minimum, gives the rule: each matching entry is in the alert policy's incident and in the audit log; a mail goes out for the first match and for each later match more than 5 minutes after the policy's previous mail; matches within those 5 minutes get no mail of their own; checks 478 (a second signature within 1 minute, a third more than 6 minutes after the first mail: two mails, three audit log entries, the incident's matches recorded) and 479; for the organisation's entries, nothing since amendment 2 (M38 overrules M14 there; §18.10) | the configuration owns them; the rate limit is the policies' setting |
| M24 (the two values in no other `env:` entry, step output, printed line, summary, error tail, committed file, name or label) | the secrets only in the `env:` of the step *Check the Google Cloud setup*, as `TF_VAR_…` (§7.1, acceptance criterion 5); `check.py` reads them only to check that they are set, prints no member address and neither value, and never prints the plan text or JSON (§7.2); the variables' `sensitive` marks keep them out of OpenTofu's diagnostics in `tofu`'s error tail, and no validation message interpolates a variable (§4.3, §4.5, M28, T16); a Google API error quoting one token creator is the accepted residual M30; the address only in `labels.email_address`; test case *no echo*; acceptance criteria 4–6; checks 474, 480, 485 | the workflow file decides where the secrets go; `check.py` is the only code that writes to the log and the summary |
| M25 (no organisation account address, no alert address in the repository or the spec) | role words and placeholders in every text of §8 and in the examples (`example.com`); review of the diff; acceptance criterion 7; check 486 (the maintainer's `grep`, who knows the addresses); the agent's search before every push (T17) | The maintainer alone knows every address, so his check 486 covers them all, before the first push and before the merge. The workflow's notes name the domain and some of the addresses, so the agent's search before every push covers every `@‹domain›` address before it becomes public. |
| M27 (one commit before the first push; no address in the branch's history) | the commit step of the spec workflow: `git reset --soft 2051f79` and one commit once the spec is approved; acceptance criterion 8 (exactly one commit directly after the consolidation); check 486 (the searches of the checkout and of the branch's commits, before the first push and before the merge, are the history check); the plan's step before the first `git push`, where the workflow pauses until the maintainer reports that both searches of 486 find nothing, and the agent's own search before every later push (T17) | the history is pushed with the branch, so it is checked before the first push |
| check-play-signing M3 (check cannot sign or change) | only read permissions added (§7.5); the own-rights row with the new lists | unchanged rule |

## 13. Responses to the spec review, round 1

Every finding is addressed; none is backlogged or ignored.

| # | Finding | Response |
|---|---|---|
| 1 | HIGH: alert C's organisation half routed into the bucket `_Default` | Addressed with the reviewer's preferred fix as proposal T14: the sink's destination is `logging.googleapis.com/projects/‹project_id›`, its writer gets `roles/logging.logWriter` (§1, §4.2, §5, §7.4, §8.1 *The organisation* and the check's table row). §11's fallback now stops the move before step 10 and leaves the decision to the maintainer; no documentation text narrows M14. R2.3 says so. |
| 2 | MEDIUM: `group:` token creators | Addressed: only `user:` (§4.3 validation, message and description, §7.2 redaction, §7.4 reason, §8.1 step 3 and the check's table row, §10.1, check 484, §12 M10, R3.3). |
| 3 | MEDIUM: check 476 can create a key | Addressed: 476 lists and deletes any user-managed key at once, records the check as failed and repeats step 4 of *The organisation*. |
| 4 | MEDIUM: *Organization Administrator* unverified | Addressed: step 0 of *The organisation* (verify, or self-grant in the console), run at step 1 of the move (§3, *Moving a project into an organisation* step 1); rows in §9 and §11. |
| 5 | MEDIUM: leftover *Project Creator* of the owner account | Addressed: step 8 of *The organisation* removes it; check 476 tests its absence. |
| 6 | NIT: bare address not masked | Addressed in §7.2 and the test case *masking* (§10.1). |
| 7 | NIT: "the script's list of 26" | Reworded in §10.1 and acceptance criterion 3 (`CHECKER_PERMISSIONS` of `check-test.py`). |
| 8 | NIT: "already reads the state object" | Reworded in §7.2: the role permits it; `check.py` now fetches it itself. |
| 9 | NIT: section order | §4.5 is now *The address in OpenTofu*, §4.6 *The plans of the move*; references in §3, §11, §12 and acceptance criterion 6 updated. |
| 10 | NIT: reviewer row without the account | Addressed in §7.4 (one reason, no keys or policy requests) and §10.1. |
| 11 | NIT: "each of the project's roles" | Reworded in §6 and §8.1 to "The project roles include …". |
| 12 | NIT: "cannot be revoked earlier" | Replaced in §6 and §8.1 by disabling the account as the way to stop all access at once. |
| 13 | NIT: preferred credential path inside M6 | M6 keeps "describes both ways"; the preference is proposal T13, cited in R5.1. |
| 14 | NIT: check 473 cites the withdrawn 446 | 473 names `PLAY_UPLOAD_HSM_CERTIFICATE` and the SHA-256 of check 471's `sign` summary. |
| 15 | NIT: one-time setup step 1 order | Step 1 starts with "*(organisation)* After step 1 of The organisation". |
| 16 | NIT: only `principalSubject` extracted | A and B also extract `email` from `principalEmail`; 478 reads "in one of its labels". |

## 14. Responses to the spec review, round 2

| # | Finding | Response |
|---|---|---|
| 1 | MEDIUM: M14's "every" against the 5-minute notification rate limit | Addressed: the maintainer answered Q1 with "MUST (a)" (2026-12-29); the rule is in M14, R2.1 and §12 M14. Also: the *Alerts* text of §8.1 uses only verified wording ("at most once in 5 minutes per alert policy; further matches in that time are in the incident and the audit log"), §11 has a row for the rate limit and `auto_close`, and check 478 signs three times (0, 1 and 6 minutes) and counts the mails. |
| 2 | MEDIUM: `monitoring.alertPolicies.list` and `monitoring.notificationChannels.list` without a use | Addressed with the preferred fix: both dropped, so `playSigningChecker` gains 5 permissions, 24 in total (§1, §4.2, §7.5, §8.1, §10.1, check 481, acceptance criterion 3). §7.5 names the plan's refresh by name as the use of the two `.get`. New §11 row, verified by 480. This follows M19 and R4.1 ("only the read permissions that the plan needs"). |
| 3 | NIT: case-sensitive comparisons | Addressed: `reviewer_token_creators` accepts only lower case (§4.3, its message, its description and check 484); `clean()` replaces case-insensitively (§7.2); the owner and token-creator domain tests lower the address first (§7.4); §10.1 gains an upper-case redaction case and mixed-case domain cases. |
| 4 | NIT: exact-text references | NFR 2 cites §4.3 and §5–§8; acceptance criterion 7 cites §7.2, §7.4 and §7.6. |
| 5 | NIT: new setup inside an organisation | *The organisation* gains, after step 8: "For a new project: steps 0–2, then the one-time setup up to its first `apply`, then steps 3–8, with the `apply` of step 5." |
| 6 | NIT: check 475's accounts | 475 names the super admin for the organisation's and the billing account's policies and the owner account for the project's. |

### Question for the maintainer (answered: "MUST (a)", 2026-12-29)

**Q1. What "every" means in M14 (MUST).** Log-match alert policies mail at most once per notification period, and
Google's minimum period is 5 minutes. A second signature by an outsider within 5 minutes of the first mail is in the
incident and in the audit log, but gets no mail of its own.

- (a) M14 stays MUST, met by this rule: each matching entry is in the alert policy's incident and in the audit log;
  a mail goes out for the first match and for each later match more than 5 minutes after the policy's previous mail;
  matches within those 5 minutes get no mail of their own. Check 478 verifies the rule; if Google behaves otherwise,
  the rule and the text are corrected and you decide again (§11).
- (b) A mail for each entry: a second path (a log sink to Pub/Sub and a function that sends the mail), with code to
  maintain, a further service account and its own cost.

Recommendation: (a). One mail per burst is enough to make you look, and the audit log and the incident hold every
entry.

## 15. Responses to the spec review, round 3

Every finding is addressed; none is backlogged or ignored. No maintainer decision changes.

| # | Finding | Response |
|---|---|---|
| 1 | MEDIUM: check 478 timed from the first signature; "in the incident" not checked | Addressed with the reviewer's fix: 478 notes the first mail's time, signs a second time within 1 minute and a third time at least 6 minutes after the first mail was sent, and records the mails and what the incident shows. §12 M14 cites the new timing. §11's rate-limit row adds "each matching entry is shown in the policy's incident", verified by 478, with the same consequence. |
| 2 | MEDIUM: no step places check 479 before step 10 | Addressed: §3 row 9 ends with check 479 and the stop; the sentence after §3's table places 479 between steps 9 and 10. 479 runs after step 8 and before step 9 of *Moving a project into an organisation*. In §8.1 that procedure's step 8 is split: step 8 runs steps 3–5 of *The organisation* and the `apply` with `org_log_sink_writer`, and the new step 9 runs steps 6–8 once a mail for an organisation change has arrived, and says to stop if none arrives. The later steps are renumbered 10 and 11. |
| 3 | NIT: `roles/billing.creator` possibly never granted | Step 7 of *The organisation* ends: "If `gcloud` answers that the binding is not found, the domain never held that role; continue." |
| 4 | NIT: escaping of the pool prefix | §5 gives the HCL `local.signing_principal_regex`, the filter fragment, and the resulting filter text with `\\.`. |

## 16. Revision 1 (maintainer decisions of 2026-12-29)

The maintainer's decisions of `revision-1.md` are M23–M27; M28–M30 are his answers of the same day (quoted below). They replace M17, M22 and T7 and everything of §7.2 that
was built on the output `check_inputs`. Every other decision keeps its text and its strength; M1, M3 and M5 name the
accounts and the domain by role words now (M25), with the same meaning.

| Item | Applied in |
|---|---|
| R1-1, the two values are repository secrets | M23; R2.5, R2.6, R4.4, R4.5, NFR 4; §1 (the tree and the text), §3 row 11, §4.3 (the descriptions, `terraform.tfvars.example`), §4.5, §7.1 (the `env` of the check step, the header comment), §7.2 (the secrets' checks and messages, what GitHub masks, drift), §8.1 (step 8, *Alerts*, *Reviewer access*, *Checking the Google Cloud setup*), §9, §11, §12 M24. The log sink's writer identity is not a secret: M29 gives the reason. The domain and the organisation's number are repository variables (M29, `PLAY_SIGNING_ORGANIZATION`). |
| R1-2, what goes away | M24; R2.7–R2.9; acceptance criteria 3–6; §4.4 (no output `check_inputs`), §4.5 (no `ignore_changes`), §7.2 (no state read, no `::add-mask::`, no redaction), §10.1 (the cases *state inputs*, *masking* and *redaction* are gone; *plan inputs* and *no echo* are new), §12 M24. The `sensitive` marks stay, and *no echo*, 480 and 485 check that neither value is in a run's log, and 486 that none is in the repository. |
| R1-3, placeholders and role words | M25; R6.1; requirements' *Terms*; M1, M3, M5; §1's tree, §2, §3 (the steps and the failures), §8.1 (*The organisation*, step 3), check 476; acceptance criterion 7; check 486. The spec does not rely on the domain's name. |
| R1-4, other | M26; R1.7, R3.4, R5.4; T3 and T12 are kept; §8.1 step 8 creates the secrets; checks 480 and 486 name the secrets and the addresses only by placeholders. The review round after this revision checks M23–M26 and that no real address remains. |
| R1-5, one commit before the first push | M27; R6.2; acceptance criterion 8; check 486; T17 (the first push waits for the maintainer's searches; the agent searches before every later push); §12 M25, §12 M27. |
| Maintainer's answers of 2026-12-29 (below) | the strengths of M23–M27 as listed; M28 (the list secret `PLAY_SIGNING_REVIEWER_TOKEN_CREATORS` stays, the MAY of M10 is not used, no case rule, both variables `sensitive` with their comment): R2.5, R2.6, R3.3, R4.5, §1, §3 row 11, §4.2, §4.3, §4.5, §6, §7.1, §7.2, §7.4, §8.1, checks 474, 480 and 484, §10.1, §12 M10 and M24; M29 (T15 confirmed): R4.4, §7.2; M30 (the accepted residual): R2.8, §4.5, §7.2, §12 M24. The orchestrator's explanation of the `sensitive` marks is the proposal T16. |

The archived round-4 review (verdict APPROVED) had one NIT: step 9 of *Moving a project
into an organisation* waited for a mail that no step triggered, and step 8's label omitted the owner account's
`apply`. Addressed: step 8 is labelled "(super admin, then owner account)", and step 9 makes the change (grant and
remove `roles/browser` for the owner account at the organisation) before it waits for the mail; check 479 refers to
that step.

### Maintainer instructions of the approval and the plan step (2026-12-29)

| Item | Applied in |
|---|---|
| NIT 1, the text of the workflows overview paragraph | M31; §0 (earlier decisions kept), §7.1 (the header comment), §8.1 (the workflows paragraph). |
| NIT 2, the token creators' domain is a proposal | R3.3 ends "*Proposal (T4):* …"; R4.5 ends "… which hold no credential (M31)". |
| NIT 3, the *Summary* | requirements' *Summary* names M1–M33; design's citation style too. |
| NIT 4, "user account (Cloud Identity)" | §2 (`‹each organisation account›`), check 486, acceptance criterion 7. |
| M31, "no secret" means no secret with a credential | R4.5; §0, §7.1, §8.1 (workflows paragraph). |
| M32, FORKING.md §7 | §8.1 (FORKING.md). |
| M33, the alert address is not lowered | R2.5; §8.1 step 8. |

### Questions for the maintainer (answered 2026-12-29)

The questions were asked after the first draft of revision 1, which had replaced the list secret by a single secret
`PLAY_SIGNING_OWNER_ACCOUNT`, required lower case and attributed a reason for `sensitive` and a comment text to the
maintainer without a recorded answer. The answers are quoted verbatim.

| # | Question | Answer (verbatim) | Recorded as |
|---|---|---|---|
| Q1 | One secret `PLAY_SIGNING_OWNER_ACCOUNT` (only the owner account creates reviewer tokens) instead of R1-1's list `PLAY_SIGNING_REVIEWER_TOKEN_CREATORS`? With what strength? | "we stay at PLAY_SIGNING_REVIEWER_TOKEN_CREATORS. Verbatim inputs from GitHub are masked by github, tofu output is masked by tofu." | M28 (MAY): the list stays as M23; the MAY of M10 is not used |
| Q2 | Both secrets stored in lower case, enforced by the variables' validation: his decision, or a proposal? | "case in the secrets doesn't matter" | M28 (MAY): no case rule, no case validation; the configuration lowers the members (§4.2) |
| Q3, Q4 | The reason for `sensitive` (OpenTofu's diagnostics show a non-sensitive value in the tail the check prints), and the comment on each variable: his, or proposals? | "So they must be masked, with a comment that the values are not secrets in the sense of credentials, but addresses that should not published in the public repo." | M28 (MUST): both variables `sensitive`, each with that comment (§4.3); the reason about the diagnostics was the orchestrator's: T16 |
| Q5 | Strengths: M23 MAY; M24 MUST NOT for "never appears" and for no `ignore_changes`, MAY for the other removals; M25 MUST NOT; M26 MAY; M27 MUST. Correct? | "Strengths: correct." | M23–M27 as listed |
| Q6 | T15 (domain and log sink writer as repository variables; the writer not a secret): confirmed? | "true" | M29 (MAY) |
| — | (raised by the orchestrator) A Google API error inside OpenTofu's error tail could quote a single member of `PLAY_SIGNING_REVIEWER_TOKEN_CREATORS`, which neither GitHub's mask nor `sensitive` covers; it needs a broken list or a deleted account. | "that's acceptable" | M30 (MAY), an accepted residual without new code |

### Responses to the spec review after revision 1, first round

| # | Finding | Response |
|---|---|---|
| 1 | MEDIUM: M28, the strengths of M23–M27 and T15's confirmation cite answers recorded nowhere | Addressed: the questions and verbatim answers are in the table above. M28 is rewritten to what the maintainer said: the list secret of R1-1 stays, no case rule, both variables `sensitive` with his comment (MUST, his word). The reason about OpenTofu's diagnostics is the proposal T16. The single secret `PLAY_SIGNING_OWNER_ACCOUNT` is gone from the design; the owner and token-creator rows compare with the organisation's domain again, as before revision 1. |
| 2 | MEDIUM: T15 called confirmed but filed as a proposal | Addressed: T15 is M29 (MAY); T15's row says "Confirmed as M29"; R4.4 and the Summary cite M29. |
| 3 | MEDIUM: acceptance criterion 8 and check 486 require one commit at the first push | Addressed with the reviewer's fix: acceptance criterion 8 holds directly after the consolidation and before the first implementation commit; check 486 keeps only the two searches, before the first push and before the merge; §12 M27 says so. |
| 4 | NIT: T15's "prints only how many writers" | Addressed in M29's text (formerly T15): the row prints only the count; the settings message shows a malformed value, as check-play-signing M5 allows. |

### Responses to the spec review after revision 1, second round

Both findings are addressed; none is backlogged or ignored. No maintainer decision changes.

| # | Finding | Response |
|---|---|---|
| 1 | MEDIUM: R2.5 put "No `::add-mask::`" and the drift sentence under "(M28, MUST)" | Addressed with the reviewer's fix: R2.5 holds the secrets (M23, M28, MAY) and the drift sentence (M23, MAY); R2.6 holds the `sensitive` marks and their comment (M28, MUST); the new R2.7 says `::add-mask::` lines are allowed (M24, MAY) and that printing none is proposal T8. The former R2.6–R2.8 are R2.8–R2.10; §16's citations follow. Acceptance criterion 5, §7.2 and the test case *no echo* label "no `::add-mask::` line" as proposal T8. |
| 2 | NIT: the `user:` prefix tested case-sensitively | Addressed: the validation of `reviewer_token_creators` applies the regex to `lower(m)`, so the description's and §12 M10's "in any case" hold for the prefix too. |

### Responses to the spec review after revision 1, third round

Every finding is addressed; none is backlogged or ignored. No maintainer decision changes.

| # | Finding | Response |
|---|---|---|
| 1 | MEDIUM: check 486 searches only for four addresses; `‹alert address›` undefined; 486's status line | Addressed with the reviewer's fix: §2 defines `‹alert address›` and `‹each organisation account›` (every other account address of the organisation, including each token creator); both searches of 486 take one `-e` per address, including `-e '‹each organisation account›'`; §8.2 gives 486 the status line "*Not run yet (by the maintainer, before the first push and before the merge).*" |
| 2 | MEDIUM: no step makes the maintainer's search happen before the first push | Addressed as the new proposal T17, not as a maintainer decision: the reviewer's text is a way to enforce M27 (MUST), so it is recorded as a technical decision that enforces it. The agent does not push until the maintainer reports that both searches of 486 find nothing; the implementation plan pauses there (send_message, severity warning); on a hit the agent removes the address, consolidates again and asks again. R6.2, check 486 and §12 M27 cite T17. |
| 3 | NIT: §6 lets only the owner account create a token | Addressed: §6 says "A token creator (a member of `reviewer_token_creators`), signed in". Disabling the account stays with the owner account, as §6 already says. |

### Responses to the spec review after revision 1, fourth round

Every finding is addressed; none is backlogged or ignored. No maintainer decision changes.

| # | Finding | Response |
|---|---|---|
| 1 | MEDIUM: pushes after the first one are not searched; §12 M25 says only the maintainer knows the addresses | Addressed with the reviewer's fix, as part of the proposal T17 (enforcing M25 and M27, not a maintainer decision): before every later push the agent searches the checkout and the branch's commits for `@‹domain›` and the addresses named in the workflow's notes, writes the patterns nowhere in the repository, does not push on a hit, rewrites only unpushed commits, and asks the maintainer if a hit is already pushed. §12 M25 names the agent's search and has the corrected reason; §12 M27 and §16's R1-5 row cite it. M25's own text (the maintainer runs the `grep`) is R1-3's wording and stays. |
| 2 | NIT: R6.2 puts T17 inside the "(M27, MUST)" item | Addressed: R6.2 splits it off as "*Proposal (T17):*", including the agent's search before every later push. |
| 3 | NIT: §16 names files outside the repository | Addressed: §16 no longer names the two files outside the repository (the saved answers and the archived round-4 review); the answers stay quoted verbatim. |

## 17. Amendment 1: the organisation's entries reach alert C (2026-12-29)

This amendment belongs to the same change and amends this spec in place. Its maintainer decisions are M34–M36, its
proposals are T18–T22; T23 is confirmed as M36 and T24 as M37. *Amendment 2 (§18) replaces M34 and withdraws the
project's sink, T18, T19, T21 and the parts of T22 that concern the sink; §17.3 (alert B's text) and §17.13 hold.* Where §17 and an earlier section differ, §17 holds; the earlier sections point to it. The
branch is `play-signing-org-routing`, off `main` at `e66ebdd` (the merge of the original change).

### 17.1 What was observed, and the cause

On 2026-12-29, read with the reviewer's token and from the maintainer's mails:
- The organisation's sink `play-signing-org-activity` exists as §8.1 has it: destination
  `logging.googleapis.com/projects/keltkey-play-signing`, filter `log_id("cloudaudit.googleapis.com/activity")`, a
  writer identity of the form `serviceAccount:service-org-‹org_id›@gcp-sa-logging.iam.gserviceaccount.com`, which holds
  `roles/logging.logWriter` on the project.
- The organisation's own Admin Activity log holds the changes of step 9 of the move (10:59–11:05 UTC). The project
  holds no entry with a log name `organizations/…`, and alert C opened one incident only, for the project's own change
  (10:57 UTC, `SetIamPolicy` by the owner account, the `apply` with `org_log_sink_writer`). So check 479 failed for
  the organisation's half; alert C works for the project's changes.
- Alert B also mails a refused attempt: the reviewer account's `asymmetricSign`, refused with HTTP 403
  `PERMISSION_DENIED` (status code 7) at 12:28:15 UTC, sent the CRITICAL mail about one minute later. Its documentation
  text says the key "signed" and advises an upload key reset.

The likely cause: entries that a sink routes into a project pass that project's Log Router, and only the project's
sinks store them. The sink `_Required` stores the Admin Activity entries of the project itself only (as far as known),
and the sink `_Default` excludes `cloudaudit.googleapis.com/activity`. No sink matches the routed entries, so they are
dropped, and alert C never sees them. §11 foresaw this outcome of 479 (the move stops, the maintainer decides); the
maintainer decided M34.

```
organisation ‹org_id›
  sink play-signing-org-activity: Admin Activity ──► project keltkey-play-signing (as a whole; unchanged)
project keltkey-play-signing, its Log Router:
  _Required ──► bucket _Required        (the project's own Admin Activity entries)
  _Default  ──► bucket _Default         (excludes Admin Activity)
  play-signing-org-entries (new, M34): logName organizations/‹org_id›/logs/… ──► bucket _Default
alert C (log match, unchanged filter log_id("cloudaudit.googleapis.com/activity")) sees both buckets' entries (§17.9 Q1)
```

**Technology stack.** Unchanged (§1), plus the resource `google_logging_project_sink` of the provider
`hashicorp/google` `~> 8.12` already in use; the lock file does not change. No new tool, provider or module.

### 17.2 The project's sink (M34, T18, T19)

`main.tf` gains, after `google_project_iam_member.org_log_sink_writer`, exactly:

```hcl
# The organisation routes its Admin Activity entries into the project as a whole; the project decides where they are
# stored. This sink stores them in the project's bucket _Default, where alert C sees them (play-signing-organisation
# M34, T18, T19).
resource "google_logging_project_sink" "org_entries" {
  count = data.google_project.this.org_id == "" ? 0 : 1

  name                   = "play-signing-org-entries"
  description            = "Stores the entries that the organisation's log sink routes into the project."
  destination            = "logging.googleapis.com/projects/${var.project_id}/locations/global/buckets/_Default"
  filter                 = "logName=~\"^organizations/${data.google_project.this.org_id}/logs/\""
  unique_writer_identity = true

  depends_on = [google_project_service.api]
}
```

The comment above `google_project_iam_member.org_log_sink_writer` becomes: "# The writer of the organisation's log
sink writes into the project as a whole; the project's sink org_entries stores the routed entries
(play-signing-organisation M16, M34, T14)." The comment above alert C becomes "# C: every Admin Activity entry of
the project and, through the organisation's log sink and the project's sink org_entries, of the organisation
(play-signing-organisation M14, M16, M34)." The comment at the top of `main.tf` cites "M8-M11, M14-M18, M23, M34"
instead of "M8-M11, M14-M18, M23" and ends: "One service account, the reviewer's, without a key. One log sink, which
stores the entries the organisation routes into the project."

The decisions in it:
- **The filter** matches the log name only: every entry whose `logName` starts with `organizations/‹org_id›/logs/`,
  that is, every entry the organisation routes in, whatever the organisation's sink selects (M34: "the project decides
  how to handle the routing"). No entry of the project's own has such a name, so nothing of the project is stored
  twice. The regular expression is anchored; `‹org_id›` holds only digits, so nothing needs escaping.
- **The organisation's number comes from `data.google_project.this.org_id`** (T19). The configuration already reads
  this data source; it needs `resourcemanager.projects.get`, which the owner and `playSigningChecker` already hold, so
  the check gains no plan input and `terraform.tfvars` no variable. The number follows the project's real parent: a
  project moved into another organisation gets a planned update of the filter. The repository variable
  `PLAY_SIGNING_ORGANIZATION` stays the check's expectation of the parent (row *The project's organisation*), so a
  wrong parent still fails that row.
- **`count`.** Without an organisation (a fork, or a project before step 6 of the move) `org_id` is empty and there
  is no sink. A project in a folder also has an empty `org_id` and gets no sink; the row *The project's organisation*
  already fails for it. The data source is read during `plan`, so the count is known at plan time.
- **The destination** is the project's own bucket `_Default` in `global`, where the project's entries other than
  Admin Activity already lie (M34). The bucket keeps entries 30 days; the organisation's own Admin Activity log
  stays the lasting record (400 days). The organisation's Admin Activity entries are few (a handful per change), so
  their storage in `_Default` counts toward Cloud Logging's ingestion with a negligible volume.
- **The writer.** `unique_writer_identity = true` (the provider's default for project sinks, written out) gives the
  sink the project's logging service agent `service-‹number›@gcp-sa-logging.iam.gserviceaccount.com` as writer. A
  sink that writes into a log bucket of its own project needs no IAM grant, so the configuration adds none, and the
  project's policy does not change (§17.9 Q2).
- **No exclusions, not disabled**: the provider's defaults; a hand-made exclusion or `disabled` shows as plan drift.

### 17.3 Alert B's documentation text (T20)

`documentation.content` of `google_monitoring_alert_policy.sign_other`, exact:

`A key of the Play signing project signed, or was asked to sign, for a principal outside the signing workflow's pool. Open the entry in the Logs Explorer and read protoPayload.status. A status code other than 0, for example 7 (PERMISSION_DENIED), means that the request was refused and nothing was signed: check who tried, and the project's IAM policy and the organisation's. Without a status code, or with 0, the key signed: unless you signed yourself, treat it as a misuse of the upload key, check the project's IAM policy and the organisation's and the audit log, and request an upload key reset in Play Console.`

Its comment becomes "# B: every signature, and every refused attempt, by another principal (play-signing-organisation
M14, T20)." The policy's name, condition, filter, labels and severity stay: a refused attempt by another principal is
worth a CRITICAL mail too (somebody tried), and M14 asks for every `AsymmetricSign`. Alternative not chosen: a label
`status` from `protoPayload.status.code`, which would show the code in the mail itself; it changes the condition and
is not needed to tell the two apart.

### 17.4 check-play-signing (T21)

`playSigningChecker` gains `logging.sinks.get`, after `iam.serviceAccountKeys.list`: the plan's refresh of
`google_logging_project_sink.org_entries` reads the sink by its name. 25 permissions, all read permissions in
check-play-signing T3's sense, none of them in the check's forbidden lists (which already hold `logging.sinks.create`,
`.update` and `.delete`). The role's comment gains: "The project's sink adds logging.sinks.get for its plan
(play-signing-organisation T21)." `CHECKER_PERMISSIONS` of `check-test.py` gains it, and the test expects 25.

No new row and no change of a row (M19: what the plan covers gets no row): the plan shows a deleted sink as one to
create and a changed filter, destination, exclusion or `disabled` as an update. The sink adds no IAM binding, so the
row *The project's policy* is unchanged. A further sink that someone creates by hand in the project is outside the
plan; its creation is an Admin Activity entry of the project and mails alert C. The summary keeps its twelve rows,
`check.py` does not change, and the workflow file does not change.

### 17.5 The maintainer's step and the plan

The project is already in the organisation and has everything else, so this change needs one `plan` and `apply` by
the owner account on the branch, before the merge, as step 4 of the one-time setup says (read the diff of
`infra/play-signing/` including `.terraform.lock.hcl`, `init`, `plan`, read the plan, `apply`): **1 to add**
(`google_logging_project_sink.org_entries[0]`), **2 to change** (`playSigningChecker`, the alert policy
`sign_other`'s documentation), **0 to destroy**. A second `plan` shows no changes. A different count is a reason to
answer *no* and report. Then the super admin repeats the change of step 9 of *Moving a project into an organisation*
(grant and remove `roles/browser` for the owner account at the organisation) and waits for the mail; then the
pull request is merged and `check-play-signing` is started on `main`. Check 487 (§17.7) records it. Until the merge,
`check-play-signing` on `main` is not started: `main`'s plan would show the new sink as one to destroy.

### 17.6 TECHNICAL.md

`‹…›` is literal. Each change replaces the text of `main` (§8.1 as merged):

1. *One-time setup*, the introduction: "and an e-mail notification channel with three alert policies (see
   [Alerts](#alerts)). It creates no other service account." becomes "an e-mail notification channel with three alert
   policies (see [Alerts](#alerts)), and, when the project lies in an organisation, the log sink
   `play-signing-org-entries`, which stores the entries that the organisation routes into the project in the
   project's bucket `_Default` (see [The organisation](#the-organisation)). It creates no other service account."
2. *The organisation*, the bullet "**Changes of the organisation are alerted.**" becomes:

   > - **Changes of the organisation are alerted.** The organisation's log sink `play-signing-org-activity` routes
   >   the organisation's Admin Activity audit log into the project as a whole, and the project decides where routed
   >   entries are stored: its log sink `play-signing-org-entries`, which the configuration creates, stores every
   >   entry with a log name `organizations/‹org_id›/logs/…` in the project's bucket `_Default`, where the alert
   >   *Change in the Play signing project* sees it. Without that sink the project stores none of them: neither its
   >   sink `_Required` nor its sink `_Default` takes them.

3. *The organisation*, step 5: "…; the owner account writes it into `org_log_sink_writer` and runs `apply`, which lets
   the sink write into the project." gains at its end: "The project's sink `play-signing-org-entries` exists from the
   first `apply` after the project lies in the organisation."
4. *The organisation*, after "From step 5 on, each of these steps sends a mail of *Change in the Play signing
   project*." a new paragraph:

   > **A setup without the project's sink.** If `tofu plan` shows `google_logging_project_sink.org_entries[0]` to be
   > created, the organisation's changes reach no alert yet. The owner account applies the change from its branch
   > before the merge, as step 4 of the one-time setup says: read the diff, `init`, `plan`, read the plan, `apply`.
   > Then the super admin makes the change of step 9 of [Moving a project into an
   > organisation](#moving-a-project-into-an-organisation), only that change, and waits for its mail *Change in the
   > Play signing project* (within 15 minutes). Then the owner account runs `gcloud logging read
   > 'logName=~"^organizations/‹org_id›/logs/"' --project ‹project_id› --bucket=_Default --location=global
   > --view=_AllLogs --freshness=1h`; it shows the entries.
   > If no mail arrives, stop and report: the alert does not see the organisation's changes. Otherwise merge the
   > change and start `check-play-signing` on `main`.

5. *Alerts*, the table's row *Play upload key used outside the signing workflow* becomes:

   > | *Play upload key used outside the signing workflow* | `AsymmetricSign` by any other principal: the owner, the super admin after granting itself a role, or anyone else, also when it was refused. The entry's status tells them apart: a status code other than 0, for example 7 (`PERMISSION_DENIED`), signed nothing; without one, the key signed, and a signature you did not make is a misuse: request an upload key reset in Play Console. |

6. *Checking the Google Cloud setup*, "**What it does.**": "24 read permissions (" becomes "25 read permissions (", and
   "`iam.serviceAccounts.get`, `iam.serviceAccounts.getIamPolicy` and `iam.serviceAccountKeys.list`)" becomes
   "`iam.serviceAccounts.get`, `iam.serviceAccounts.getIamPolicy`, `iam.serviceAccountKeys.list` and
   `logging.sinks.get`)".

`FORKING.md`, the *Specs* table and every other text stay. A fork without an organisation has no project sink; none
of the texts above applies to it beyond step 5's sentence.

### 17.7 TESTS.md

**The records.** Each check's status line (the italic text at its end) is replaced as follows; the check's text and
its number stay. The values were read with the reviewer's token or come from the maintainer's mails; they name no
run link, run id or run number and no user address (M25). The markers follow *Markers* of `TESTS.md`: ✅ where the
observations cover the whole check, ◩ with the remainder named where they cover a part (M35, and M37 for 480 and 482).

- 473 ◩: "*Partly verified on 2026-12-29 (read with the reviewer's token): the project's parent is `organizations/107731719982`, state `ACTIVE`; its billing and its policy as 475 records. Remainder: the run of `prepare-play-hsm` that signs with the upload certificate.*"
- 474: "*Not run as written: the `apply` of step 7 ran before the records; with the project's sink the plan of step 7 counts 16 to add (check 487 covers the sink).*"
- 475 ◩: "*Partly verified on 2026-12-29 (read with the reviewer's token): the project's policy names only the owner account as a user; the organisation's policy grants the personal account no role; the project is linked to the organisation's new billing account, with billing enabled. Remainder: the billing account's policy and the closing of the old billing account.*"
- 476 ◩: "*Partly verified on 2026-12-29 (read with the reviewer's token): the organisation's policy holds *Organization Administrator* for the super admin and the reviewer's account's two roles only, no binding for the domain and no temporary role; `iam.disableServiceAccountKeyCreation` and `iam.disableServiceAccountKeyUpload` are effective with `enforce: true`. Remainder: the refused `keys create`.*"
- 477: unchanged (not run yet).
- 478 ◩: "*Partly verified on 2026-12-29 (the maintainer's mail): a refused `asymmetricSign` by `play-signing-reviewer@keltkey-play-signing.iam.gserviceaccount.com` (HTTP 403, 12:28:15 UTC) sent the CRITICAL mail *Play upload key used outside the signing workflow* about one minute later, with the key, the version and the principal as labels. Remainder: the owner account's three signatures and the count of mails.*"
- 479 ◩: "*Partly verified on 2026-12-29 (the maintainer's mail): the project's own change, the `apply` with `org_log_sink_writer` (10:57 UTC, `SetIamPolicy` by the owner account), sent a mail *Change in the Play signing project*. The organisation's changes of step 9 did not reach the project: no sink of the project stored them, and no mail came. Remainder: the change of step 9 again, once the project's sink exists (check 487).*"
- 480 ✅: "*Passed on 2026-12-29 (maintainer), on `main` at `e66ebdd`: `check` passed; the downloaded log shows both secrets only masked and no address of an organisation user; the job summary reads "The settings are valid" with all twelve rows ✅ and contains no organisation user address and no alert address.*"
- 481 ✅: "*Passed on 2026-12-29 (read with the reviewer's token): 24 permissions, all reads, stage GA. (Since the project's sink the role has 25 permissions; check 487.)*"
- 482 ◩: "*Partly verified on 2026-12-29: with the token, the reviewer read the key `upload` (HSM, RSA 4096, version 1 enabled), both pools (listed, active), the service accounts (only the reviewer's, without a user-managed key), the three alert policies (A without severity, B `CRITICAL`, C `WARNING`, each with 300 s and one channel), the e-mail channel (enabled), the IAM policies, the audit logs, the billing link (475) and the organisation policies (476). Remainder: the `logging read` of 477's entries (477 not run yet) and the providers of both pools.*"
- 483 ◩: "*Partly verified on 2026-12-29: `testIamPermissions` grants the reviewer's account only reads on the project, the key and its own account; a real `asymmetricSign` was refused with HTTP 403 `PERMISSION_DENIED` on `cloudkms.cryptoKeyVersions.useToSign`. Remainder: the key ring's permissions and the HTTP 401 after one hour.*"
- 484 ◩: "*Partly verified on 2026-12-29 (read with the reviewer's token): the reviewer's account's policy grants `roles/iam.serviceAccountTokenCreator` only to the owner account. Remainder: the personal account's refused impersonation and the two `plan`s.*"
- 485: unchanged (not run yet).
- 486 ✅: "*Passed before the first push of pull request #117 (2026-12-29), on its head `18712ec`, which stayed its last commit before the merge `e66ebdd`: the branch's checkout and its commits held no organisation account address and not the alert address (searched on the maintainer's behalf; the maintainer confirmed "nothing found").*"

479 becomes ✅ only when 487 has passed; that record is written then, not in this change.

**The new check**, appended after 486:

487. ⬜ **The project's sink** — on the branch `play-signing-org-routing`, after reading the diff of `infra/play-signing/` and `.terraform.lock.hcl`: the plan shows 1 to add (`google_logging_project_sink.org_entries[0]`), 2 to change (`playSigningChecker` and the alert policy *Play upload key used outside the signing workflow*), 0 to destroy; after `apply` a second plan shows no changes; as the owner account, `gcloud logging sinks describe play-signing-org-entries --project ‹project_id›` shows the destination `logging.googleapis.com/projects/‹project_id›/locations/global/buckets/_Default` and the filter `logName=~"^organizations/‹org_id›/logs/"`. The super admin makes the change of step 9 of *Moving a project into an organisation* (TECHNICAL.md): a mail *Change in the Play signing project* arrives within 15 minutes for the organisation's `SetIamPolicy`. Then the owner account runs `gcloud logging read 'logName=~"^organizations/‹org_id›/logs/"' --project ‹project_id› --bucket=_Default --location=global --view=_AllLogs --freshness=1h`; it shows the entries. After the merge, as the owner account, `gcloud iam roles describe playSigningChecker --project ‹project_id›` lists exactly the 25 permissions of [Checking the Google Cloud setup](TECHNICAL.md#checking-the-google-cloud-setup), and `check-play-signing` on `main` passes. *Not run yet (by the maintainer).*

### 17.8 Error handling

| Operation | Failure | Recoverable? | The caller receives | Logged |
|---|---|---|---|---|
| `apply`, the project's sink | the destination bucket does not exist (`_Default` not in `global`) | yes; fatal for that `apply` | the Logging API's error; the state keeps what was applied | OpenTofu's output; the maintainer reports it, and the spec's location is corrected to the one `gcloud logging buckets list --project ‹project_id›` shows |
| `apply`, `playSigningChecker` | IAM refuses `logging.sinks.get` in a custom role | yes; fatal for that `apply` | the IAM API's error | OpenTofu's output; reported, the spec names the permission the API accepts |
| the project's sink | it stores nothing (487's `logging read` is empty) | yes, after a decision | no mail for step 9's change | the maintainer reports it; §17.9 Q2 and Q3 |
| alert C | the entries are in `_Default`, but no mail comes | yes, after a decision | no mail | the maintainer reports it; §17.9 Q1 |
| check, plan | the role lacks `logging.sinks.get` (applied configuration older than `main`) | yes, `apply` | the plan row's existing `tofu plan failed (exit 1): ‹tail›` | job summary, annotation |
| check on `main` between the `apply` and the merge | `main`'s plan shows the sink to destroy and the role and alert B to change | yes, merge first | the plan row's `3 changes pending: …` | job summary, annotation; §17.5 says not to start it then |

### 17.9 Facts not verified from here

The agent cannot reach Google's documentation or the project. Each fact is verified by the named check; if it does
not hold, the maintainer is told and decides; the fallback is a proposal, not decided here.

| # | Fact | Verified by | If it does not hold (fallback, for the maintainer to decide) |
|---|---|---|---|
| Q1 | Alert C's log-match condition matches entries that a sink of the project defined by the user stores in `_Default`, as it matches the project's own entries in `_Required` | 487 (the mail for step 9's change) | A bucket-scoped log-based metric on `_Default` with the filter of the project's sink, and a fourth alert policy with a metric-threshold condition on it (count above 0) for the organisation's changes: two more resources, `logging.logMetrics.get` for `playSigningChecker`, and a mail without the principal and the method unless the metric defines them as labels |
| Q2 | The project's sink writes into a bucket of its own project without an IAM grant | 487 (`logging read` shows the entries) | The configuration grants the sink's writer identity `roles/logging.bucketWriter` on the project, and the row *The project's policy* allows that member with that role |
| Q3 | Routed entries keep their log name `organizations/‹org_id›/logs/…` | 487 (`logging read` with that filter) | When the read is empty, `gcloud logging read 'protoPayload.methodName="SetIamPolicy"' --project ‹project_id› --bucket=_Default --location=global --view=_AllLogs --freshness=1h` shows the routed entries' log name if they are stored; the filter is corrected to it |
| Q4 | The project's `_Default` bucket lies in `global` | the `apply` of 487 | see §17.8, first row |
| Q5 | `logging.sinks.get` is allowed in a custom role and is all the plan needs to refresh the sink | the `apply` of 487 (the role's update) and the check run on `main` of 487 | the permission that the API or the plan's 403 names replaces or joins it |
| Q6 | `data.google_project.this.org_id` is the organisation's number without a prefix | the plan of 487 (the filter it shows) and `sinks describe` | the configuration strips the prefix |

### 17.10 Testing

- **Unit (`check-test.py`).** `CHECKER_PERMISSIONS` gains `logging.sinks.get`; *the checker role only reads* expects 25
  permissions. The *configuration* tests gain one: `main.tf` has exactly one `resource "google_logging_project_sink"`,
  named `org_entries`, whose block contains `name                   = "play-signing-org-entries"`, the destination
  ending in `/locations/global/buckets/_Default"` and `data.google_project.this.org_id` in its `filter` and in its
  `count`. No other test changes; the resource list of `google_project_iam_member` stays.
- **OpenTofu.** `tofu fmt -check -recursive`, `tofu init -backend=false -lockfile=readonly` and `tofu validate` in the
  job `play-signing-infra` and locally.
- **Other.** `tests/changes.sh` already runs the check's test when `main.tf` changes; actionlint over the workflows,
  which do not change. The Gradle gate only if app files change (none do).
- **Integration**, by the maintainer only: check 487 and the remainder of 479.

### 17.11 Requirements, enforcement and open points

- M34 (MAY) is not checked strictly. M14 (MUST) for the organisation's entries is enforced by the project's sink
  (managed: a deleted or changed sink is plan drift, and its change mails C) and verified by 487 (§12 M14).
- M25 (MUST NOT) holds for every text of §17: role words and placeholders only; the records name the reviewer
  account's address, which is a service account of the project, and the organisation's number, which is not a secret
  (M23).
- M27 was met for pull request #117. This branch starts from `e66ebdd`, whose history holds no address (486). T17's
  pause before the first push holds: the workflow pauses, the orchestrator runs check 486's two searches on the
  maintainer's behalf, and the agent pushes only after they find nothing; before every later push the agent runs its
  own search (T17).
- **Open points, answered (M35):** Q1–Q6 of §17.9 are verified by their checks, and a fallback is decided only if
  its check fails; the markers of §17.7 (the brief's Q7), as proposed. M37 (✅ for 480, ◩ for 482) settles two of
  those markers and is put to the maintainer at the approval pause. The maintainer's further question (the billing account's
  IAM policy for the reviewer) is §17.13.

### 17.12 Responses to the orchestrator's proposals of the brief

| Proposal | Decision |
|---|---|
| Alert B's text also covers a refused attempt; detection stays | Taken as T20 (§17.3), with the status code as the distinction. |
| The organisation's number from a variable or a data source | The data source (T19, §17.2). |
| A further read permission or a new row for `check-play-signing` | `logging.sinks.get` (25 permissions); no new row (T21, §17.4). |
| The records of 473–486 as "passed" | Recorded with the observed values; ◩ with the remainder named where the observations cover only part of the check (§17.7), confirmed by the maintainer (M35), and M37 for 480 and 482. |

### 17.13 The reviewer reads the billing account's IAM policy (T23, M36)

The maintainer asked (2026-12-29; the wording of his question is not on record in this change's sources, his answer is quoted in M36) whether the reviewer account should also read the IAM policy of the organisation's
billing account (who holds which role on it), so that the billing part of check 475 (M2: the personal account holds
no role on the billing account) becomes verifiable by the reviewer. *Proposal (T23), confirmed as M36 (MAY):* yes, by
the narrowest grant that works, made by hand.

- **Who grants it.** The billing account lies outside the project, and the configuration's provider acts only inside
  the project as the owner account, which holds only *Billing Account User*; so OpenTofu cannot grant it (as for the
  reviewer's organisation roles, M11). The super admin, who created the billing account and administers it, grants it
  by hand.
- **Which role.** First the reviewer's token is tried as it is: billing accounts created in an organisation inherit
  the organisation's IAM policy, and the reviewer account's *Security Reviewer* at the organisation may already hold
  `billing.accounts.getIamPolicy` (not verifiable from here, Q8). If the read is refused, the super admin grants
  *Billing Account Viewer* (`roles/billing.viewer`) on the billing account itself, not at the organisation, so that it
  covers this one billing account only. To be verified against Google's role reference in the check (Q8):
  `roles/billing.viewer` holds `billing.accounts.getIamPolicy` and only `get` and `list` permissions of billing
  (the account, its costs and spending information, prices, budgets, credits, the project links), none that changes
  anything (`billing.accounts.update`, `billing.accounts.setIamPolicy`, `billing.accounts.close`,
  `billing.resourceAssociations.create`, `billing.budgets.create`, `billing.budgets.update`).
- **What else it reveals.** With *Billing Account Viewer* the reviewer also reads the billing account's costs, its
  spending and transactions (and, per Google's description, the invoices shown in the console's *Billing*), its
  budgets and its prices; not the payments profile's payment methods, which the super admin's Google payments profile
  holds outside Cloud IAM. M8 already lets the reviewer read the project's billing link; the costs are the costs of
  this one project. The maintainer accepted it (M36): "The role also shows costs and invoices to the reviewer - that's acceptable."
- **Not alerted.** A change of the billing account's IAM policy is written to the billing account's own audit log
  (`billingAccounts/‹billing_account›/logs/…`), neither to the project's nor to the organisation's, so alert C does
  not mail it (M14 covers the project and the organisation; alerts on the billing account are not part of this
  change). The grant and its removal are steps of the super admin.
- **Withdrawal.** The super admin removes the binding with `remove-iam-policy-binding`; disabling the reviewer account
  (§6) stops it at once with every other read.

**TECHNICAL.md** (in addition to §17.6):

7. *The organisation*, step 6 gains at its end: "Then the owner account (a token creator, see [Reviewer
   access](#reviewer-access)) creates a reviewer token and runs `gcloud billing accounts get-iam-policy
   ‹billing_account› --access-token-file=‹file›`. If that is refused with `billing.accounts.getIamPolicy`, the super
   admin runs `gcloud billing accounts add-iam-policy-binding ‹billing_account›
   --member=serviceAccount:play-signing-reviewer@‹project_id›.iam.gserviceaccount.com --role=roles/billing.viewer`.
   *Billing Account Viewer* only reads, but it shows the billing account's costs, transactions and budgets too. This change of the billing account sends no mail: it is written to the billing account's own audit log."
8. *Reviewer access*, the table gains after the row *Organization Policy Viewer*: "| billing account (only if the
   organisation's roles do not suffice) | *Billing Account Viewer* (`roles/billing.viewer`) | the billing account's
   IAM policy; also its costs, transactions, budgets and prices |". The sentence "The project roles include
   `resourcemanager.projects.get`, which also shows the project's billing link." stays.

For a setup that has done step 6 already (upstream), the maintainer runs only the new part of step 6.

**TESTS.md**, appended after 487:

488. ⬜ **The reviewer reads the billing account's policy** — with a reviewer token in a shell without other credentials: `gcloud billing accounts get-iam-policy ‹billing_account› --access-token-file=‹file›` succeeds and names no member of the personal account (this completes the billing part of 475). If *Billing Account Viewer* was granted: `gcloud iam roles describe roles/billing.viewer` lists `billing.accounts.getIamPolicy` and only `get` and `list` permissions; `testIamPermissions` on `billingAccounts/‹billing_account›` with the reviewer's token grants none of `billing.accounts.update`, `billing.accounts.setIamPolicy`, `billing.accounts.close`, `billing.resourceAssociations.create`, `billing.budgets.create`, `billing.budgets.update`. Record which role gave the read. *Not run yet (by the maintainer).*

The record of 475 keeps its remainder ("the billing account's policy and the closing of the old billing account")
until 488 and the closing have been done.

**Facts not verified from here.**

| # | Fact | Verified by | If it does not hold (fallback, for the maintainer to decide) |
|---|---|---|---|
| Q8 | Whether *Security Reviewer* at the organisation already reads the billing account's policy; that `roles/billing.viewer` holds `billing.accounts.getIamPolicy` and only reads | 488 | If `roles/billing.viewer` holds a permission that changes something, it is not granted; the super admin reads the billing account's policy for 475 himself, as today |

**Requirements.** R3 gains item 7 (M36); acceptance criterion 18 covers the texts. The configuration,
`check.py` and the check's rows do not change for T23 (the billing account is outside what the check reads, M19).

### 17.14 Responses to the spec review of amendment 1, round 2

| # | Finding | Response |
|---|---|---|
| 11 | MEDIUM: the correction of the markers of 480 and 482 was written into M35 | Addressed. M35 holds only the maintainer's answer again (✅ for 480, 481, 482 and 486). The correction is the proposal T24 (◩ for 480 and 482); R7.6, §17.7 and §17.12 cite "M35, and T24 for 480 and 482". At the approval pause the maintainer is asked about T24 by name: "480 and 482 ◩ instead of the ✅ you agreed to?" If he confirms, T24 becomes a maintainer decision (MAY) with his answer quoted; if he declines, §17.7 and R7.6 get ✅ for both again. |
| 12 | NIT: the requirements' introduction omits 487, 488 and M36; 482's pools | Addressed: "checks 473–488"; the *Amendment 1* paragraph names M36 and the new checks 487 and 488; R7.6's 482 says "both pools (listed, active)". |
| 13 | NIT: text 7 adds a change to step 6 that sends no mail | Addressed: text 7 ends with "This change of the billing account sends no mail: it is written to the billing account's own audit log." |

Round 1's findings 1–10 were closed by commit `d0a9b52` (the review of round 2 records each).

## 18. Amendment 2: no alert for the organisation's changes; the sinks go (2026-12-29)

This amendment belongs to the same change and amends this spec in place. Its maintainer decisions are M38–M41, its
proposals T25–T29. Where §18 and an earlier section differ, §18 holds. The branch is `play-signing-no-org-sinks`, off
`main` at `f2ef994` (the merge of amendment 1). Requirement 8 holds the requirements.

### 18.1 What was observed

On 2026-12-29, read with the reviewer's token and from the maintainer's inbox:
- After the `apply` of amendment 1 (14:37 UTC), the organisation's Admin Activity entries reached the project: the
  organisation's `SetIamPolicy` that added `roles/logging.viewer` (14:58:48 UTC, received 14:58:50) and the one that
  removed it (16:29:13 UTC, received 16:29:14) are stored in the project's bucket `_Default`, with the log name
  `organizations/107731719982/logs/cloudaudit.googleapis.com%2Factivity` and `resource.type` `organization`. So the
  project's sink worked (§17.9 Q2, Q3, Q4 and Q6 held).
- Alert C opened no incident for either entry, and no mail came after the `apply` mails of 14:37 UTC. Google's
  troubleshooting documentation for log-based alerts: they do not support entries of non-project parent resources
  such as organisations, even when a sink routes them into a project. So §17.9 Q1 did not hold, and check 487 failed.
- Alert C works for the project's own changes: it mailed `SetIamPolicy`, `UpdateRole` (of `playSigningChecker`) and
  `CreateSink` by the owner account.
- The reviewer's token reads the organisation's own Admin Activity log directly (`entries:list` with `resourceNames`
  `organizations/107731719982`), without any sink.

The fallback of §17.9 Q1 (a log-based metric and a fourth alert policy) was put to the maintainer with the option of
no organisation alert; he chose the latter (M38). With no alert on them, the organisation's entries in the project have
no use, so both sinks go (M40).

**Technology stack.** Unchanged (§1), minus the resource type `google_logging_project_sink`. No new tool, provider,
module or resource type; the lock file does not change.

### 18.2 The configuration (M40, T25)

`main.tf`:
- `google_project_iam_member.org_log_sink_writer` and its comment are deleted.
- `google_logging_project_sink.org_entries` and its comment are deleted. `data.google_project.this` stays: §5 uses its
  `number`.
- The comment at the top becomes exactly:

  ```hcl
  # The Cloud HSM signing key and the trust path from GitHub's environment play-signing to it (check-play-signing M7;
  # cloud-hsm-signing M1, M3, M11, M15, M29, T8-T11), the reviewer's read-only account and the alerts
  # (play-signing-organisation M8-M11, M14, M15, M18, M23). Two workload identity pools: the signing pool, whose
  # principal alone has the signing role on the key ring, and the check pool, whose principal alone has the read-only
  # role on the project. One service account, the reviewer's, without a key.
  ```

- `playSigningChecker` loses `logging.sinks.get`, and its comment loses the sentence "The project's sink adds
  logging.sinks.get for its plan (play-signing-organisation T21)." (§18.4).
- Alert C's comment becomes `# C: every Admin Activity entry of the project (play-signing-organisation M14, M38, M39).`
  and its `documentation.content` the text of §18.3.

`variables.tf` loses the variable `org_log_sink_writer`, `outputs.tf` the output `org_log_sink_writer`, and
`terraform.tfvars.example` its two lines (the comment "# The writer identity that the organisation's log sink shows;
empty until the sink exists." and `org_log_sink_writer     = ""`). No other resource, variable or output changes.

The configuration never managed the organisation's sink; the super admin deletes it by hand (§18.7). A fork without
an organisation had neither sink and gets no change but alert C's text and `playSigningChecker`'s 24 permissions (0 to
add, 2 to change, 0 to destroy).

Against the project as it is, the plan is **0 to add, 2 to change** (`google_project_iam_custom_role.checker`,
`google_monitoring_alert_policy.change`), **2 to destroy** (`google_logging_project_sink.org_entries[0]`,
`google_project_iam_member.org_log_sink_writer[0]`), and the output `org_log_sink_writer` is removed. A second `plan`
after the `apply` shows no changes. A different count is a reason to answer *no* and report.

### 18.3 Alert C's documentation text (M39, T26)

`documentation.content` of `google_monitoring_alert_policy.change`, exact:

`The Admin Activity audit log of the Play signing project has a new entry: a change of IAM, the audit configuration, a pool or provider, a role, a key, a service account, an alert, a log sink or the project. If it is not your apply or your step, check the entry in the Logs Explorer.`

Compared with §5, "or of its organisation" and "an organisation policy" go: an organisation policy is set at the
organisation, whose entries alert C does not see. "a log sink" stays: a sink created in the project is a change of the
project. The policy's name *Change in the Play signing project*, its condition, filter
`log_id("cloudaudit.googleapis.com/activity")`, labels, severity `WARNING` and rate limit stay. Alert B's text of
§17.3, which tells the reader to check "the project's IAM policy and the organisation's", stays: a right granted at the
organisation is one cause of a signature outside the workflow.

### 18.4 check-play-signing (T25)

- **The workflow file.** Both script steps lose the line
  `ORG_LOG_SINK_WRITER: ${{ vars.PLAY_SIGNING_ORG_LOG_SINK_WRITER }}`. Nothing else changes.
- **`check.py`.** The docstring's "optional ORGANIZATION and ORG_LOG_SINK_WRITER" becomes "optional ORGANIZATION".
  `SINK_WRITER_PATTERN`, the reading of `ORG_LOG_SINK_WRITER` in `read_settings` with its message, the value
  `org_log_sink_writer` and its entry in `run_plan`'s list of `TF_VAR_…` names are deleted. The settings no longer
  know the repository variable: if it is still set, it is not read and no message names it.
- **The row *The project's policy*** loses the allowance "at most one member matching
  `serviceAccount:[a-z0-9-]+@gcp-sa-logging.iam.gserviceaccount.com` with `roles/logging.logWriter`", its counter and
  the reason `the project has ‹n› log sink writers, not at most one`. A `roles/logging.logWriter` binding then gives the
  existing reason `the role roles/logging.logWriter is granted to the service account ‹member›` (for a service
  account) or `the role roles/logging.logWriter is granted to a member of type ‹type›`. The project's logging service
  agent with `roles/logging.serviceAgent` stays allowed (it may be absent). The detail becomes exactly
  ``one owner (a user account of the organisation's domain), ‹n› service agents, `playSigningChecker` for the check pool, the reviewer's four roles; KMS audit logs DATA_READ, DATA_WRITE``.
- **The role.** `playSigningChecker` loses `logging.sinks.get`: the configuration manages no sink, and no row reads
  one, so no remaining read needs it. 24 permissions, the list of §7.5.
- **Unchanged:** the twelve rows and their order, every other message, the two secrets, the six required variables
  of §7.6, and the forbidden lists of *The check's own rights* (`logging.sinks.create`, `.update`, `.delete` and
  `logging.exclusions.create` stay there: holding one is a write right, whatever the configuration manages).

### 18.5 TECHNICAL.md (M41, T27)

`‹…›` is literal. Each change replaces the text of `main` (at `f2ef994`). No text names a removed resource, a
removal step or an earlier state (M41).

1. *Signing with the Cloud HSM key*, the bullet "**Each signature is in the audit log,**": "The alerts mail each
   signature and each change (see [Alerts](#alerts))." becomes "The alerts mail each signature and each change of
   the project (see [Alerts](#alerts))."
2. *One-time setup*, the introduction: "without a key (see [Reviewer access](#reviewer-access)), an e-mail
   notification channel with three alert policies (see [Alerts](#alerts)), and, when the project lies in an
   organisation, the log sink `play-signing-org-entries`, which stores the entries that the organisation routes into
   the project in the project's bucket `_Default` (see [The organisation](#the-organisation)). It creates no other
   service account." becomes "without a key (see [Reviewer access](#reviewer-access)), and an e-mail notification
   channel with three alert policies (see [Alerts](#alerts)). It creates no other service account."
3. Step 3: the sentence "`org_log_sink_writer` stays empty until the organisation's log sink exists." is deleted.
4. Step 8: "`PLAY_SIGNING_ORGANIZATION` to `‹org_id›` *(organisation)*; and, once the organisation's log sink exists,
   `PLAY_SIGNING_ORG_LOG_SINK_WRITER` from the output `org_log_sink_writer` *(organisation)*." becomes "and
   `PLAY_SIGNING_ORGANIZATION` to `‹org_id›` *(organisation)*."
5. *The organisation*, the bullet "**Changes of the organisation are alerted.** …" becomes:

   > - **Changes of the organisation are not alerted.** The alerts watch the project's audit logs. The organisation's
   >   changes are in its own Admin Activity audit log, which a reviewer token reads (see [Reviewer
   >   access](#reviewer-access)): `gcloud logging read 'log_id("cloudaudit.googleapis.com/activity")'
   >   --organization=‹org_id› --access-token-file=‹file›`. A right on the key that the organisation grants shows when
   >   it is used: each signature and each refused attempt outside the signing workflow mails *Play upload key used
   >   outside the signing workflow*. A change of the project, including the IAM policies of its key ring and its key,
   >   mails *Change in the Play signing project*.

6. *The organisation*, step 3 becomes:

   > 3. **A temporary role** for the next step: `gcloud organizations add-iam-policy-binding ‹org_id›
   >    --member=user:‹super admin› --role=roles/orgpolicy.policyAdmin`.

7. *The organisation*, step 5 (**The log sink.**) is deleted; steps 6, 7 and 8 become steps 5, 6 and 7, with their
   texts unchanged except the new step 7, which becomes:

   > 7. **The temporary roles removed:** the command of step 3 with `remove-iam-policy-binding`, and, if it was
   >    granted during a move, the same for `--member=user:‹owner account› --role=roles/resourcemanager.projectCreator`.

8. *The organisation*, "For a new project: steps 0–2, then the one-time setup up to its first `apply`, then steps
   3–8, with the `apply` of step 5." becomes "For a new project: steps 0–2, then the one-time setup up to its first
   `apply`, then steps 3–7."
9. *The organisation*, "From step 5 on, each of these steps sends a mail of *Change in the Play signing project*."
   becomes "Steps 0, 1 and 3–7 send no mail: they change the organisation or its billing account, not the project."
10. *The organisation*, the paragraph "**A setup without the project's sink.** …" is deleted.
11. *Moving a project into an organisation*, steps 8 and 9 become one step 8; steps 10 and 11 become steps 9 and 10,
    with their texts unchanged:

    > 8. **(super admin; in step 5 also the owner account)** Steps 3–7 of [The organisation](#the-organisation).

12. *Alerts*, the table's row *Change in the Play signing project* becomes:

    > | *Change in the Play signing project* | Any entry of the Admin Activity audit log of the project: a change of an IAM policy (also the key ring's and the key's), the audit configuration, a pool or provider, a role, a key or key version, a service account, an alert policy or the channel, a log sink, or the project's place. An `apply` that changes something sends one too. Changes of the organisation are not alerted (see [The organisation](#the-organisation)). |

13. *Reviewer access*, after "The project roles include `resourcemanager.projects.get`, which also shows the
    project's billing link." is added: "With its organisation roles the reviewer also reads the organisation's Admin
    Activity audit log, which holds the organisation's changes."
14. *Checking the Google Cloud setup*, **Start it**: "with an organisation also `PLAY_SIGNING_ORGANIZATION` and, once
    the organisation's log sink exists, `PLAY_SIGNING_ORG_LOG_SINK_WRITER` (output `org_log_sink_writer`); and the
    secrets" becomes "with an organisation also `PLAY_SIGNING_ORGANIZATION`; and the secrets".
15. **What it does.**: "25 read permissions (" becomes "24 read permissions (", and "`iam.serviceAccounts.getIamPolicy`,
    `iam.serviceAccountKeys.list` and `logging.sinks.get`)" becomes "`iam.serviceAccounts.getIamPolicy` and
    `iam.serviceAccountKeys.list`)".
16. The table's row *The project's policy*: "to the reviewer's account with exactly its four roles and to at most one
    log sink writer with `roles/logging.logWriter`; no binding has a condition" becomes "and to the reviewer's
    account with exactly its four roles; no binding has a condition".

`FORKING.md` names neither sink, nor the writer, nor its variable, and does not change. The *Specs* table and every
other text stay. Text 7 of §17.13 is the new step 5 of *The organisation*; its own text does not change.

### 18.6 TESTS.md (T28)

The records name no run link, run id or run number and no user address (M25); the reviewer account's address and the
organisation's number may appear. A check's text changes only where named. Markers as *Markers* of `TESTS.md` defines
them.

- 474: the text's clause "; after the log sink and `org_log_sink_writer`, the plan shows 1 to add and then none" is
  deleted; the status line becomes "*Not run as written: the `apply` of step 7 ran before the records.*"
- 475 ◩: the status line becomes "*Partly verified on 2026-12-29 (read with the reviewer's token): the project's policy names only the owner account as a user; the organisation's policy grants the personal account no role; the project is linked to the organisation's new billing account, with billing enabled; the billing account's policy as 488 records. Remainder: the closing of the old billing account.*"
- 478 ◩: the status line gains before "Remainder:": "After the `apply` at 14:37 UTC, the policy's documentation text says that the key signed or was asked to sign and how the entry's status tells the two apart (read with the reviewer's token)."
- 479 ✅: the text becomes "**Alert C** — an `apply` that changes the project sends a mail *Change in the Play signing project* within 15 minutes." and the status line "*Passed on 2026-12-29 (the maintainer's mails): alert C mailed the project's `SetIamPolicy`, `UpdateRole` and `CreateSink` by the owner account. The organisation part of this check (a change of the organisation mails alert C) is withdrawn: log-based alerts do not evaluate entries of an organisation, even when a sink routes them into the project (check 487).*"
- 481 ✅: the status line loses "(Since the project's sink the role has 25 permissions; check 487.)". The text's "24 permissions" holds again.
- 487 ✗: the status line becomes "*Run on 2026-12-29 (read with the reviewer's token, and the maintainer's mails): after the `apply` at 14:37 UTC, the organisation's `SetIamPolicy` entries of 14:58:48 UTC and 16:29:13 UTC were stored in the project's bucket `_Default` within two seconds, with the log name `organizations/107731719982/logs/cloudaudit.googleapis.com%2Factivity` and `resource.type` `organization`; alert C opened no incident for either, and no mail came. Google's troubleshooting documentation for log-based alerts: they do not support entries of non-project parent resources such as organisations, even when a sink routes them into a project.* *(Withdrawn by play-signing-organisation, amendment 2: the organisation's changes are not alerted, and neither sink exists any more; check 489. Its step numbers and its count of 25 permissions refer to `TECHNICAL.md` before this withdrawal.)*" ✗ because the check was exercised, its alert part behaves differently, and the maintainer accepted that (M38).
- 488 ✅: the status line becomes "*Passed on 2026-12-29 (read with the reviewer's token): the billing account's IAM policy grants *Billing Account Administrator* and *Billing Account User* only to accounts of the organisation's domain; the personal account holds no role. The reviewer account's organisation roles gave the read; *Billing Account Viewer* was not granted.*"
- 480: the text's "the repository variables `PLAY_SIGNING_ORGANIZATION`, `PLAY_SIGNING_ORGANIZATION_DOMAIN` and `PLAY_SIGNING_ORG_LOG_SINK_WRITER`" becomes "the repository variables `PLAY_SIGNING_ORGANIZATION` and `PLAY_SIGNING_ORGANIZATION_DOMAIN`"; the status line stays.
- 473, 476, 477, 482–486: unchanged.

**The new check**, appended after 488:

489. ⬜ **No log sink for the organisation's changes** — as the super admin, with a temporary *Logs Viewer* at the organisation (`gcloud organizations add-iam-policy-binding ‹org_id› --member=user:‹super admin› --role=roles/logging.viewer`, removed afterwards with `remove-iam-policy-binding`), `gcloud logging sinks list --organization=‹org_id›` lists only `_Default` and `_Required`. As the owner account, on the change's branch, after reading the diff of `infra/play-signing/` and `.terraform.lock.hcl`, and without `org_log_sink_writer` in `terraform.tfvars`: the plan shows 0 to add, 2 to change (`playSigningChecker` and the alert policy *Change in the Play signing project*), 2 to destroy (`google_logging_project_sink.org_entries[0]` and `google_project_iam_member.org_log_sink_writer[0]`); after `apply` a second plan shows no changes; `gcloud logging sinks list --project ‹project_id›` lists only `_Default` and `_Required`; `gcloud projects get-iam-policy ‹project_id›` grants `roles/logging.logWriter` to no member; `gcloud iam roles describe playSigningChecker --project ‹project_id›` lists exactly the 24 permissions of [Checking the Google Cloud setup](TECHNICAL.md#checking-the-google-cloud-setup). With a reviewer token, the alert policy *Change in the Play signing project* has the documentation text of `infra/play-signing/main.tf`, which does not name the organisation. After the merge, `check-play-signing` on `main` passes, and its row *The project's policy* names no log sink writer. *Not run yet (by the maintainer).*

### 18.7 The upstream removal (pull request's description, M41, T29)

These steps go into the pull request's description, not into `TECHNICAL.md` (M41). In this order:

1. **(super admin)** `gcloud organizations add-iam-policy-binding ‹org_id› --member=user:‹super admin›
   --role=roles/logging.configWriter`; `gcloud logging sinks delete play-signing-org-activity --organization=‹org_id›`;
   `gcloud logging sinks list --organization=‹org_id›` lists only `_Default` and `_Required`; then the first command
   with `remove-iam-policy-binding`. No mail comes (M38).
2. **(owner account)** Delete the line `org_log_sink_writer = …` and its comment from `terraform.tfvars`. On the branch
   `play-signing-no-org-sinks`, as step 4 of the one-time setup says: read the diff of `infra/play-signing/` including
   `.terraform.lock.hcl`, `init`, `plan`; it shows 0 to add, 2 to change, 2 to destroy (§18.2); `apply`; a second
   `plan` shows no changes. Alert C mails the project's changes.
3. **(maintainer)** Delete the repository variable `PLAY_SIGNING_ORG_LOG_SINK_WRITER` (*Settings › Secrets and
   variables › Actions › Variables*).
4. **(maintainer)** Merge the pull request and start `check-play-signing` on `main`; it passes (check 489).

Until step 4's merge, `check-play-signing` on `main` is not started: `main`'s plan would show the project's sink and,
with the repository variable set, the writer's binding to create, and the role and alert C to change.

Why this order. The organisation's sink goes first: while it exists, it writes into the project with the writer's
`roles/logging.logWriter`, and once step 2 removes that binding, its writes fail and Google reports sink errors. The
line in `terraform.tfvars` goes before the `plan`, so that OpenTofu is given no value for a variable it no longer
declares. The repository variable is no longer read by `main` after the merge, so step 3 could come later too; it
comes before the merge so that no step is left after it. The entries of the organisation already stored in
`_Default` stay until the bucket's 30 days have passed.

### 18.8 Error handling

| Operation | Failure | Recoverable? | The caller receives | Logged |
|---|---|---|---|---|
| step 1, `sinks delete` | refused (403 `logging.sinks.delete`) | yes; the temporary role of step 1 is missing | `gcloud`'s 403 | — ; grant it and repeat |
| check 489, `sinks list --organization` | refused (403 `logging.sinks.list`) | yes; the temporary *Logs Viewer* is missing | `gcloud`'s 403 | — ; grant it, repeat, remove it afterwards |
| step 1, `sinks delete` | the sink is not found | yes; nothing to delete | `gcloud`'s 404 | — ; check the name with `sinks list` and continue |
| step 2, `plan` | the counts differ from §18.2 | yes, after a decision | the plan's summary | OpenTofu's output; answer *no* and report |
| step 2, `plan` | a warning about a value for the undeclared variable `org_log_sink_writer` | yes | OpenTofu's warning | delete the line and repeat |
| step 2, `apply` | the sink's or the binding's deletion refused | yes; fatal for that `apply` | the API's error; the state keeps what was done | OpenTofu's output; report it |
| steps 1 and 2 in the other order | the organisation's sink fails to write into the project | yes; do step 1 | Google's sink error reports | the organisation's sink's errors; they stop when it is deleted |
| check on `main` before the merge | `main`'s plan shows the sink and the binding to create and the role and alert C to change | yes, merge first | the plan row's `‹n› changes pending: …` | job summary, annotation |
| check, project's policy | someone grants `roles/logging.logWriter` in the project | yes | the row's existing reason for a service account's or member's role | job summary, annotation |

### 18.9 Testing

- **Unit (`check-test.py`).**
  - `CHECKER_PERMISSIONS` loses `logging.sinks.get`; *the checker role only reads* expects 24 permissions.
  - `SINK_WRITER`, the `roles/logging.logWriter` binding of the healthy project policy, the `org_log_sink_writer`
    entries of the settings values, the `ORG_LOG_SINK_WRITER` part of the settings test and of the plan-inputs test,
    the assertion "1 log sink writers" and the case "the project has 2 log sink writers, not at most one" are deleted;
    the filter of the mixed-case owner case no longer names `roles/logging.logWriter`.
  - *project policy* gains: a binding `roles/logging.logWriter` for
    `serviceAccount:service-org-1@gcp-sa-logging.iam.gserviceaccount.com` gives the reason
    `the role roles/logging.logWriter is granted to the service account serviceAccount:service-org-1@gcp-sa-logging.iam.gserviceaccount.com`;
    the healthy row's detail contains no "log sink writer".
  - *plan inputs* gains: with `ORG_LOG_SINK_WRITER` set in the environment, the settings pass, their values hold no
    `org_log_sink_writer`, and the faked `tofu` receives no `TF_VAR_org_log_sink_writer`.
  - *configuration*: the list of `google_project_iam_member` resources is `["checker", "reviewer"]`; the test of the
    project's sink is replaced by one that `main.tf` has no `resource "google_logging_project_sink"` (the check's role
    cannot read a sink, so a managed sink would make its plan fail).
- **OpenTofu.** `tofu fmt -check -recursive`, `tofu init -backend=false -lockfile=readonly` and `tofu validate` in the
  job `play-signing-infra` and locally where OpenTofu exists.
- **Other.** `tests/changes.sh` already runs the check's test when `main.tf` or the check's folder changes; actionlint
  over `check-play-signing.yml`. The Gradle gate only if app files change (none do).
- **Integration**, by the maintainer only: check 489.

### 18.10 Requirements, enforcement and open points

- **M14 (MUST)** holds for alerts B and C on the project; M38 (MAY) removes the organisation from it. §12's M14 row
  says so. No enforcement remains for the organisation's entries.
- **M41 (MUST NOT)** is enforced by review of the diff of `TECHNICAL.md` and `FORKING.md` against §18.5 and by
  acceptance criteria 19 and 22: no sink, no writer, no removal step, no earlier state.
- **M25 (MUST NOT)** holds for every text of §18: role words and placeholders only; the records name the reviewer
  account's address and the organisation's number (M23).
- **M27 and T17.** This branch starts from `f2ef994`, whose history holds no address (486 for pull request #117, and
  the search before the push of amendment 1). T17's pause before the first push holds: the workflow pauses, the
  orchestrator runs check 486's two searches on the maintainer's behalf, and the agent pushes only after they find
  nothing; before every later push the agent runs its own search.
- **Q13 (settled, 2026-12-29):** the orchestrator's reading of the billing account's IAM policy, recorded in the
  brief: the policy holds only *Billing Account Administrator* and *Billing Account User*, both for accounts of the
  organisation's domain, and no binding for the reviewer account, so the reviewer account's organisation roles gave
  the read and *Billing Account Viewer* was not granted (not a maintainer statement). 488's record of §18.6 ends with
  that sentence and stays ✅.

### 18.11 Facts not verified from here

| # | Fact | Verified by | If it does not hold |
|---|---|---|---|
| Q9 | The plan of step 2 of §18.7 counts 0 to add, 2 to change, 2 to destroy | 489 | answer *no* and report |
| Q10 | *Logs Configuration Writer* at the organisation lets the super admin delete the organisation's sink | step 1 of §18.7 | the role that `gcloud`'s 403 names replaces it for that step |
| Q11 | The reviewer account's organisation roles read the organisation's Admin Activity audit log (text 5 and 13 of §18.5) | observed on 2026-12-29 with the reviewer's token (`entries:list`, §18.1) | — |
| Q12 | The super admin's standing role *Organization Administrator* does not list the organisation's sinks; *Logs Viewer* at the organisation does | observed on 2026-12-29: the console's *Log Router Sinks* page of the organisation failed to load until the super admin granted itself `roles/logging.viewer` (the `SetIamPolicy` ADD of 14:58:48 UTC, §18.1), and listed the sinks afterwards; check 489 grants it for its first part, step 1 of §18.7 lists while holding *Logs Configuration Writer* | the role that `gcloud`'s 403 names replaces *Logs Viewer* in check 489 |

### 18.12 Responses to the brief's proposals

| Proposal | Decision |
|---|---|
| Everything the sinks brought in goes, `playSigningChecker` back to 24 unless a remaining read needs it | Taken as T25 (§18.2, §18.4); no remaining read needs `logging.sinks.get`. The super admin's temporary *Logs Configuration Writer* of the setup goes too: only the sink needed it. |
| The order of the upstream removal | Taken as T29 (§18.7), with the reasons. |
| TESTS.md: 479's organisation part and 487 withdrawn, new checks for the removal, the records of 479, 487, 488 and 478 | Taken as T28 (§18.6): 479 narrowed to the project (✅), 487 ✗ and withdrawn, one new check 489, 475's remainder reduced to the old billing account; 474 and 481 lose their notes on the sink. |
| FORKING.md if it mentions them | It does not; no change. |

### 18.13 Responses to the spec review of amendment 2

| # | Finding | Response |
|---|---|---|
| 1 | Check 489 lists the organisation's sinks without a role that allows it | Addressed: 489's first part grants the super admin a temporary *Logs Viewer* at the organisation and removes it afterwards, so the check runs on its own; Q12 in §18.11 records the observation; §18.8 has the 403 row. |
| 2 | Acceptance criteria 3 and 10 still require the removed sink and texts | Addressed: criterion 3 names §4.2 as §18.2 amends it; criterion 10 names §8.1 as §17.6, §17.13 and §18.5 amend it. |
| 3 | The tree shows +6 read permissions | Addressed: +5. |
| 4 | M26 has no amendment note | Addressed: M26 notes that the setup's temporary Logs Configuration Writer goes with the sink (T25). |
| 5 | T22 listed as withdrawn in full | Addressed in the requirements' intro and the citation style: T22 is withdrawn as far as it concerns the project's sink. |
| 6 | §18.2 understates a fork without an organisation | Addressed: such a fork also gets `playSigningChecker`'s 24 permissions, 0 to add, 2 to change, 0 to destroy. |
| 7 | Check 480 still names the removed repository variable | Addressed: §18.6 drops the variable from 480's text; the status line stays. |
| 8 | Removal step 2 leaves the comment line | Addressed: the line and its comment are deleted. |
| 9 | New move step 8 names only the super admin | Addressed: "(super admin; in step 5 also the owner account)". |

### 18.14 Responses to the spec review of amendment 2, round 2

| # | Finding | Response |
|---|---|---|
| 1 | Acceptance criterion 1 still requires the sink-writer cases of §10.1 | Addressed: criterion 1 names §10.1's cases "as §17.10 and §18.9 amend them"; §10.1 has a note that §18.9 removes the `ORG_LOG_SINK_WRITER` and `TF_VAR_org_log_sink_writer` cases and the sink writers of the project-policy case. |
| 2 | Criterion 20 says "a fourth `google_project_iam_member`" | Addressed: "a `google_project_iam_member` resource other than `checker` and `reviewer`". |
| 3 | Text 9 of §18.5 also covers step 2, which mails alert C in a move | Addressed: "Steps 0, 1 and 3–7 send no mail: they change the organisation or its billing account, not the project." |
| 4 | Withdrawn check 487 points to a renumbered step and to 25 permissions | Addressed: 487's new status line adds "Its step numbers and its count of 25 permissions refer to `TECHNICAL.md` before this withdrawal." |

### 18.15 Responses to the spec review of amendment 2, round 3

| # | Finding | Response |
|---|---|---|
| 1 | Q13 is still an open point, but the brief's later answer settles it | Addressed: §18.6 states 488's full status line, ending "The reviewer account's organisation roles gave the read; *Billing Account Viewer* was not granted." (✅); §18.10 replaces the open point with a settled note attributed to the orchestrator's reading of the policy; Requirement 8 item 7's 488 bullet adds the sentence. |
| 2 | T28 does not list check 480 | Addressed: "the records of 474, 475, 478, 479, 481, 487 and 488, the text of 480, and the new check 489". |
| 3 | The amendment note of §10.1 nests italics | Addressed: "the sink writers of the project-policy case" (also in §18.14's row 1). |
| 4 | Requirement 7's heading says "withdrawn" | Addressed: "(amendment 1; partly withdrawn by amendment 2)". |
