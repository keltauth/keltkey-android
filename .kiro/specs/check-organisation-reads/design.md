# KeltKey — Design: check-organisation-reads, the check of the Play signing setup also reads the organisation

Related: [requirements](requirements.md) ("R*n*") · [spec conventions](../../steering/keltkey-specs.md) · [workflow rules](../../steering/keltkey-workflows.md) · [check-play-signing design](../check-play-signing/design.md) · [play-signing-organisation design](../play-signing-organisation/design.md)

**Citation style.** This spec's maintainer decisions are **M1–M13**, its proposals **T1–T6**. Decisions of earlier
specs are qualified with their spec folder name; so is the first citation in a comment
(`check-organisation-reads M4`).

## 0. Decision log

### Maintainer decisions

The maintainer gave M1 ("Two is it then") and M6 in the workflow's chat, M2–M5 and M7–M10 as answers to the
orchestrator's questions (2026-12-29: "1 a", "yes please", "4 agreed", "5 … these should be checked", "6 agreed",
"7 Saturday 04:38 UTC, so I have time over the weekend to analyze security issues", "8 agreed", "yes please"), the
correction of M10 and M11 on the spec review (2026-12-29), and M12 and M13 on review round 4 (2026-12-30:
"agreed", to the orchestrator's recommendation of one service account for everything and no `testIamPermissions`
at the organisation).

| # | Strength | Decision | Overrules |
|---|---|---|---|
| M1 | MAY | **Two roles.** `playSigningChecker` stays the project's custom role under OpenTofu. A new custom role at the organisation, `playSigningOrganizationChecker`, holds the organisation reads; the super admin creates it and binds it by hand. The reviewer account's roles stay as they are. *(M12: both roles are bound to the check's service account, not to the pool.)* | **play-signing-organisation M19**, as far as the check has no row for the organisation's policy and reads only the project |
| M2 | MAY | **Who can sign follows from the allow-lists:** at the organisation no allow-listed role holds the signing permission (the row asserts the check role's exact permissions); in the project exactly the signing pool and the project's single owner can sign (the existing rows). A missing owner, any other signer or a Google service agent that can sign fails. No secret names the owner. | — |
| M3 | MAY | **No Cloud Asset Inventory and no Policy Analyzer.** Everything is read directly: the organisation's IAM policy, the organisation policies, the organisation role's definition. No `cloudasset.googleapis.com`, no analysis permission. | — |
| M4 | MAY | **The organisation's IAM policy is checked against an allow-list** (R2.1); any role or member not on it, a custom role that can sign included, fails the row. | — |
| M5 | MAY | **The organisation policies row checks exactly `iam.disableServiceAccountKeyCreation` and `iam.disableServiceAccountKeyUpload`**, the two the maintainer set. The managed constraints are not checked by name. If Google retires the legacy names, the row fails and the documentation follows. | — |
| M6 | MAY | **A weekly schedule:** Saturdays 04:38 UTC (`38 4 * * 6`). | **check-play-signing M6**, as far as the check runs by hand only |
| M7 | MAY | **A scheduled run where the check is not set up is skipped** and does not fail; a run started by hand fails as today. | — |
| M8 | MAY | **The row *The check's own rights* covers the organisation:** the row asserts the organisation role's exact permissions. *(M13: without `testIamPermissions` on the organisation.)* | — |
| M9 | MAY | **`playSigningChecker` does not change** (24 reads). Only if the first real call is refused for a consumer-project reason does `serviceusage.services.use` go into it (§5, check 491). | — |
| M10 | MAY | **Kept proposals, corrected:** the new rows are skipped without `PLAY_SIGNING_ORGANIZATION`; an unreadable organisation fails the row with the permission named; the super admin's order of §4; no new secret. GitHub mails a failed scheduled run to the account that last changed the `cron` line or last enabled the workflow; here that is the agent account, whose mails reach the maintainer's mailbox, which he accepts. `TECHNICAL.md` MAY describe the option of disabling and enabling the workflow so that the mail goes to the maintainer's own account. | **check-play-signing M10**, as far as GitHub mails a failed scheduled run |
| M11 | MAY | **`tests/changes.sh` also runs `check-test.py` for a change of `check-play-signing.yml`.** | — |
| M12 | MAY | **One key-less service account for all of the check's reads.** `play-signing-checker` in the project, managed by OpenTofu, reached only by impersonation from the pool `github-check`: the pool's principal set gets the impersonation right on exactly this account, set authoritatively like the reviewer account's policy, and no other member. In the project it holds `playSigningChecker` (bound by OpenTofu; the binding moves from the pool's principal set to the account); at the organisation `playSigningOrganizationChecker`, bound by hand by the super admin to the account. The pool's principal set holds no role in the project. The organisation reads stay the direct calls of M3. | **check-play-signing M7**, as far as the read-only role is bound to a principal of the pool; the check having no service account (check-play-signing's workflow comment and `TECHNICAL.md`), and the reviewer's being the project's only service account (play-signing-organisation M19's row *Only the reviewer's service account*) |
| M13 | MAY | **No `testIamPermissions` at the organisation.** The allow-list and the organisation role's exact permissions show that the check holds nothing that changes anything there. The own-rights row keeps testing the project. | — |

### Proposals

| # | Decision | Where |
|---|---|---|
| T1 | The role's three permissions and the APIs. | §2 |
| T2 | The rows, their texts. | §3 |
| T3 | The workflow's trigger, skip condition and token step. | §5 |
| T4 | Documentation and checks 490–492. | §7, §8 |
| T5 | The project's rows for the check's service account. | §3 |
| T6 | The configuration of the check's service account. | §4 |

### Kept

check-play-signing M3 (MUST NOT: no right to sign or change, now at the organisation too) and M13 (MUST),
play-signing-organisation M24 and M25 (MUST NOT) hold unchanged. Every other decision of check-play-signing and
play-signing-organisation that the table does not overrule holds. The pool `github-check`, its provider and its
attribute condition do not change.

## 1. Files

`.github/workflows/check-play-signing.yml`, `.github/workflows/check-play-signing/check.py`,
`.github/workflows/check-play-signing/check-test.py`, `.github/workflows/tests/changes.sh`,
`infra/play-signing/main.tf`, `infra/play-signing/outputs.tf`, `TECHNICAL.md`, `TESTS.md`, this spec. Nothing under
`.github/actions/`.

## 2. The role and the APIs (T1)

Google's page [Identity federation: products and
limitations](https://docs.cloud.google.com/iam/docs/federated-identity-supported-services) says for Resource
Manager: "The Organizations API doesn't support identity federation." The check therefore calls every API with the
access token of its service account (M12), not with the federated token; the limitation does not apply to service
accounts.

`organizations/‹org_id›/roles/playSigningOrganizationChecker`, stage GA, exactly:

| Permission | For | Call (Google's REST reference) |
|---|---|---|
| `resourcemanager.organizations.getIamPolicy` | the organisation's IAM policy | `POST https://cloudresourcemanager.googleapis.com/v1/organizations/‹org_id›:getIamPolicy`, body `{"options": {"requestedPolicyVersion": 3}}` |
| `orgpolicy.policy.get` | the effective organisation policies | `GET https://orgpolicy.googleapis.com/v2/projects/‹project_number›/policies/iam.disableServiceAccountKeyCreation:getEffectivePolicy` and `GET https://orgpolicy.googleapis.com/v2/projects/‹project_number›/policies/iam.disableServiceAccountKeyUpload:getEffectivePolicy` (no `constraints/` prefix) |
| `iam.roles.get` | the role's own definition | `GET https://iam.googleapis.com/v1/organizations/‹org_id›/roles/playSigningOrganizationChecker` |

The Org Policy reference names `orgpolicy.policies.get` for `getEffectivePolicy`; Google's permission list has no
such permission, and *Organization Policy Viewer* grants the reads with `orgpolicy.policy.get`. Google's
custom-role support list marks all three permissions of the table `SUPPORTED`. If §4 step 3 still refuses one, the
super admin stops, and the maintainer decides. A refusal of the call itself shows only at check 491, after the
merge; then a new change replaces the permission in the constant, the test and `TECHNICAL.md`, and the super admin
runs §4 step 2,
`gcloud iam roles update playSigningOrganizationChecker --organization=‹org_id› --permissions=‹the three›`, and
§4 step 5.

The organisation policies are read as the project's effective policy: it includes the organisation's policy and
any override on the project; the role is inherited by the project. `orgpolicy.googleapis.com`,
`cloudresourcemanager.googleapis.com` and `iamcredentials.googleapis.com` are already in `local.services`; no API is
added.

## 3. The rows (T2, T5)

Two new rows after *The project's organisation*: **The organisation's IAM policy** and **The organisation
policies**. *Only the reviewer's service account* is renamed **The project's service accounts**. 14 rows in all.
Each runs whatever another row returned. `check.py` gets the constants `CHECKER_ACCOUNT_ID =
"play-signing-checker"` and `WORKLOAD_IDENTITY_USER = "roles/iam.workloadIdentityUser"`; the check's account is
`play-signing-checker@‹project_id›.iam.gserviceaccount.com` (`checker_email(cfg)`). A service account's address is
not a person's and may appear in a reason, as today.

**The organisation's IAM policy** passes when the bindings are exactly:
- `roles/resourcemanager.organizationAdmin`: one `user:` member, in `PLAY_SIGNING_ORGANIZATION_DOMAIN` (any case);
- `roles/iam.securityReviewer` and `roles/orgpolicy.policyViewer`: the reviewer's account, each once;
- `organizations/‹org_id›/roles/playSigningOrganizationChecker`: the check's service account, once;

no binding has a condition, and no other role or member appears. A reason names the role and the member's type
(`member_type`), a service account by its address, never a person's address: for example "the role
roles/billing.creator is granted to a member of type domain", "roles/resourcemanager.organizationAdmin has 2 user
members, not one". The detail of a pass: "the super admin (a user account of the organisation's domain), the
reviewer's two roles, `playSigningOrganizationChecker` for the check's service account". Audit configurations are
not checked.

**The organisation policies** passes when, for each of the two constraints, the response's `spec.rules` holds at
least one rule `{"enforce": true}` without `condition` and no rule with `"enforce": false`. A missing `spec` or
empty `rules` counts as not enforced. Reason: "iam.disableServiceAccountKeyUpload is not enforced for the project".

**The project's policy** expects `playSigningChecker` for `serviceAccount:‹checker_email›` instead of the pool's
principal set; any role of the pool's principal set fails as a member of type `principalSet`, through the existing
generic reason. The missing-binding reason becomes "the check's service account does not hold
playSigningChecker".

**The project's service accounts** passes when the project has exactly the reviewer's and the check's accounts,
each enabled and without a user-managed key; the reviewer's IAM policy is checked as today; the check's IAM policy
has exactly one binding, `roles/iam.workloadIdentityUser`, without a condition, whose only member is
`check_principal(cfg)`. Reasons, for example: "the project has no service account play-signing-checker@…", "the
service account play-signing-checker@… has a binding for the role ‹role›, not only roles/iam.workloadIdentityUser",
"a member of type ‹type› may impersonate play-signing-checker@…, not only the check pool's principal set". Detail:
"the reviewer's and the check's: enabled, no key; the reviewer's tokens only for accounts of the organisation's
domain, the check's only for the check pool".

**The check's own rights** asks `SERVICE_ACCOUNT_FORBIDDEN` on the check's account too, besides the reviewer's.
With an organisation it reads the role's definition: `includedPermissions` equal to the three of §2, `deleted` not
true, else a reason naming the difference. There is no `testIamPermissions` on the organisation (M13). The signing
permission needs no organisation entry: the existing call on the key reports inherited rights too.

**No organisation** (`PLAY_SIGNING_ORGANIZATION` empty): the two new rows show `➖` and "skipped, no
organisation", and the own-rights row reads no organisation role; its detail is "no right to sign or change; the
organisation skipped, no organisation". The heading stays "failed, ‹failed› of 14 checks" or "passed"; a skipped
row is neither failed nor subtracted from 14.

**Failures.** An HTTP 403 (`error.status == 403`) of a call of §2 gives the reason `str(error)` (the call, the
status and Google's message, as for every `ApiError`), followed by "; the check's service account needs
‹permission› at the organisation: the maintainer's steps in TECHNICAL.md, Checking the Google Cloud setup".
Google's message stays in the reason because a 403 can also be a refused consumer project or a disabled service
(§5's fallback) or name another permission (§2's fallback). Any other failure gives the existing `ApiError`
reason. Nothing is retried. `ApiError` gets an attribute `status`: the HTTP status, or `None` for a network or JSON
failure; a row turns a 403 into the permission reason by `error.status == 403`, not by parsing the message.

## 4. The configuration and the maintainer's steps (T6)

`infra/play-signing/main.tf`, next to the reviewer's account and in its style:
- `google_service_account.checker`: `account_id = "play-signing-checker"`, display name "Play signing checker",
  description "Read-only access for check-play-signing. No key; tokens by impersonation from the pool github-check
  only.";
- `data.google_iam_policy.checker` with the one binding `roles/iam.workloadIdentityUser` for the check pool's
  principal set (the member that `google_project_iam_member.checker` holds today), and
  `google_service_account_iam_policy.checker`, authoritative;
- `google_project_iam_member.checker`: `member = "serviceAccount:${google_service_account.checker.email}"`;
- the header comment: two key-less service accounts, the reviewer's and the check's; the check pool's principal set
  can only impersonate the check's account. `outputs.tf` gets `check_service_account` (the address).

`roles/iam.workloadIdentityUser` is the role Google documents for a pool impersonating a service account; it holds
no right to sign or to change the key or the project. The organisation policies against service-account keys cover
the new account as they cover the reviewer's.

Placeholders only (M25). Before the merge, in this order:

1. The owner runs `tofu apply` from the branch `check-organisation-reads`. It creates the account and its policy
   and moves `playSigningChecker` from the pool's principal set to the account; alert C mails the changes. From
   now until the merge, `check-play-signing` on `main` fails (its token step does not yet impersonate); do not
   start it.
2. The super admin: `gcloud organizations add-iam-policy-binding ‹org_id› --member=user:‹super admin› --role=roles/iam.organizationRoleAdmin`
3. `gcloud iam roles create playSigningOrganizationChecker --organization=‹org_id› --title="Play signing organization checker" --stage=GA --permissions=resourcemanager.organizations.getIamPolicy,orgpolicy.policy.get,iam.roles.get`
   If it is refused with `PERMISSION_DENIED` right after step 2, wait two minutes and run it again (step 2's role
   takes time to take effect).
4. `gcloud organizations add-iam-policy-binding ‹org_id› --member=serviceAccount:play-signing-checker@‹project_id›.iam.gserviceaccount.com --role=organizations/‹org_id›/roles/playSigningOrganizationChecker`
5. Step 2 with `remove-iam-policy-binding`.

Then the maintainer merges and starts the check by hand on `main` (check 491). Steps 2 to 5 send no mail (they
change the organisation, not the project). A run while a temporary role of the super admin exists fails *The
organisation's IAM policy*, which is intended.

## 5. The workflow (T3)

**Token.** The step *Get the federated Google credentials* keeps `google-github-actions/auth` at its pinned commit
and gets `service_account: ${{ steps.settings.outputs.service_account }}` and `token_format: access_token`. The
action exchanges the OIDC token through the pool and then impersonates the account; its credentials file holds the
impersonation, so `tofu` and the state backend also run as the account. The step *Check the Google Cloud setup*
takes `AUTH_TOKEN: ${{ steps.auth.outputs.access_token }}` (one hour; the job's timeout is 20 minutes). Chosen
over `generateAccessToken` in `check.py`, because that would leave `tofu` on the federated token, which no longer
holds a project role, and would add token code to `check.py`. `check.py settings` writes
`service_account=play-signing-checker@‹project_id›.iam.gserviceaccount.com` to `GITHUB_OUTPUT`, from the project
id of `PLAY_UPLOAD_HSM_KEY_RING`, when `GITHUB_OUTPUT` is set, and skips that line otherwise (a local run); no
new repository variable. The refusal "Google refused the check's token" also
names the impersonation: the account must exist and allow the check pool, which the last `apply` sets up.

**Schedule.** `on:` gets `schedule: - cron: "38 4 * * 6"` next to `workflow_dispatch`. The job `check` gets the
line `if: ${{ github.event_name != 'schedule' || vars.PLAY_SIGNING_CHECK_PROVIDER != '' }}`, spelled exactly so: a
scheduled run where the check is not set up shows the job as skipped, requests no token and is not a failure (M7).
A scheduled run is on `main`, so *Check the settings* and the pool's condition accept it; it needs no input.

**Header comment.** It runs by hand and every Saturday; a failure is the failed run, which GitHub mails to the
account that last changed the `cron` line or last enabled the workflow. "no service account … whose only role holds
read permissions" becomes: GitHub's OIDC token is exchanged through the pool `github-check`, whose provider admits
only this workflow file on main, for the key-less service account `play-signing-checker`, whose two roles, on the
project and at the organisation, hold read permissions only. The summary and the log of a scheduled run are public
like every run's; they hold rows and counts only.

**Old-state texts in the code.** The auth step's comment "Direct Workload Identity Federation into the check
pool." becomes "Workload Identity Federation through the check pool, then impersonation of the check's service
account; the credentials file holds the impersonation, so tofu and the state backend run as the account."
`check.py`'s docstring for `settings` says that it also writes `service_account=` to `GITHUB_OUTPUT` when that
variable is set and skips it otherwise. The detail of *The project's policy* reads "`playSigningChecker` for the
check's service account" instead of "for the check pool".

A scheduled run can overlap an `apply` and then show pending changes; the documentation says to start it again.

`tests/changes.sh` (M11): the pattern of `check_play_signing` also matches `\.github/workflows/check-play-signing\.yml$`,
and its comment names the workflow file.

**Fallback of M9.** If the first run's organisation calls, or an existing call, are refused with a reason about
the consumer project or `serviceusage.services.use` (check 491), a new change adds `serviceusage.services.use` to
`playSigningChecker` in `infra/play-signing/main.tf` and `TECHNICAL.md`'s list, and the header
`x-goog-user-project: ‹project_id›` to the organisation calls in `check.py`.

## 6. Tests (`check-test.py`)

Unit tests with the replaced `http` function, as today:
- a healthy organisation passes all 14 rows;
- the organisation's IAM row fails for each of: a `domain:` creator role, a temporary role of the super admin, a
  second `organizationAdmin` user, an `organizationAdmin` user outside the domain, a reviewer role missing or a
  third one, a custom role, a conditional binding, the check role missing or held by the pool's principal set; no
  reason contains a `user:` address;
- the policies row fails for each constraint not enforced, enforced with a condition, with `enforce: false`, or
  with no `spec` or empty `rules`;
- the project's policy fails when the pool's principal set holds `playSigningChecker` or any role, or the check's
  account lacks it;
- the service-accounts row fails for: the check's account missing, disabled or with a user-managed key; a third
  account; a second role or a condition on the check's account; a second member, or a member other than the check
  pool's principal set, with `roles/iam.workloadIdentityUser`;
- own rights fail for a granted permission on the check's account and for an organisation role with one permission
  more, one less, or `deleted`; no call goes to `organizations/‹org_id›:testIamPermissions`;
- without `PLAY_SIGNING_ORGANIZATION`: the two rows are `➖`, no organisation URL is called, the run passes;
- a 403 on each call of §2 fails only its row, and the reason holds both Google's message from the fixture and the
  permission; the other rows run;
- every new call uses its documented method (§2); the policies row calls exactly the two URLs of §2;
- `settings` writes the `service_account` line to `GITHUB_OUTPUT` when it is set, and writes nothing there and does
  not fail when it is unset;
- `CHECKER_ACCOUNT_ID` and `WORKLOAD_IDENTITY_USER` equal the account id and the role in `infra/play-signing/main.tf`,
  as the test compares the reviewer's constants today;
- the configuration test `test_the_roles_are_bound_only_where_they_should_be` asserts afterwards: the
  `google_service_account` resources are exactly `["reviewer", "checker"]`, and the checker's block holds
  `account_id = "play-signing-checker"`; `google_iam_workload_identity_pool.check.name` occurs exactly once, in
  `data "google_iam_policy" "checker"`, in a binding for `roles/iam.workloadIdentityUser` with that one member;
  `google_service_account_iam_policy.checker` uses `data.google_iam_policy.checker.policy_data`; there is no
  `google_service_account_iam_member` and no `google_service_account_iam_binding`;
  `google_project_iam_member.checker` holds `google_project_iam_custom_role.checker.id` and
  `serviceAccount:${google_service_account.checker.email}`; the `google_project_iam_member` resources stay exactly
  `["checker", "reviewer"]`; its other assertions (the signing pool's binding) stay;
- the workflow file, read as text (the standard library has no YAML parser): the non-blank lines from `on:` up to
  the next line that starts without a space are exactly `on:`, `  workflow_dispatch:`, `  schedule:`,
  `    - cron: "38 4 * * 6"`; the job `check` holds §5's `if:` line; the auth step holds the `service_account:` and
  `token_format: access_token` lines of §5, and `AUTH_TOKEN` is `steps.auth.outputs.access_token`.

`tests/changes.sh` has no test of its own; AC7 is shown by running it on the diffs. The configuration is checked
with `tofu fmt -check` and `tofu validate`.

## 7. Documentation (T4)

`TECHNICAL.md`, *Checking the Google Cloud setup*: the check's service account `play-signing-checker`, without a
key, reached only from the pool `github-check` by impersonation, with `playSigningChecker` on the project and
`playSigningOrganizationChecker` (three reads) at the organisation; the steps of §4; the two new rows, the renamed
service-accounts row and the changed project-policy and own-rights rows in the table; their failures; that it runs
every Saturday at 04:38 UTC as well as by hand, that GitHub turns off scheduled workflows of a public repository
after 60 days without activity (turn it on again under *Actions*), and that GitHub mails a failed scheduled run to
the account that last changed the `cron` line or last enabled the workflow. As an option (M10): to receive the
mail on his own account, the maintainer disables and enables the workflow under *Actions › check-play-signing*,
with e-mail for failed workflows on under *Settings › Notifications › Actions*, and repeats this after the 60-day
disable or after another account changes the schedule. "Nothing else is notified" is replaced. The opening's "has
no service account" becomes "reads as its own key-less service account". *The check can only read*: the pool
`github-check` admits only `check-play-signing.yml` on `main` and can only impersonate the check's account, whose
two roles hold only read permissions; the trust statement (only the workflow on `main` reaches it) is unchanged.
*What it does*: the token is exchanged and the account impersonated; "The federated identity has the custom role
`playSigningChecker` on the project and nothing else" becomes "The service account has `playSigningChecker` on the
project (24 reads), `playSigningOrganizationChecker` at the organisation (three reads, see below), and nothing
else". The configuration's paragraph: `playSigningChecker` bound on the project to the check's service account, the
two service accounts, "It creates no other service account" kept. *The organisation*: the check's role among the
organisation's roles. *Reviewer access* and the statements on the project's service accounts name both accounts.
The workflows paragraph: "started by hand" becomes "by hand and weekly", and the `check-play-signing` test job
also runs when `check-play-signing.yml` changed. *What the log shows*: "the roles of the project's and the
organisation's policies and the e-mail addresses of service accounts", and the sentence "The check's identity can
read the organisation's IAM policy, which names the super admin, as it can read the project's, which names the
owner. The check prints neither. A changed `check.py` on `main` could print them, which is information, not a right
to change anything." Current state only.

## 8. Checks (T4)

- **490** ⬜ *The check's identity* — after §4, `gcloud iam service-accounts get-iam-policy
  play-signing-checker@‹project_id›.iam.gserviceaccount.com` shows only `roles/iam.workloadIdentityUser` for the
  check pool's principal set, and `gcloud iam service-accounts keys list --managed-by=user` lists none;
  `gcloud iam roles describe playSigningOrganizationChecker --organization=‹org_id›` lists exactly the three
  permissions; `gcloud organizations get-iam-policy ‹org_id›` shows the role only for the check's account and no
  `roles/iam.organizationRoleAdmin`; `gcloud iam roles describe` of `roles/resourcemanager.organizationAdmin`,
  `roles/iam.securityReviewer`, `roles/orgpolicy.policyViewer`, `roles/editor`, `roles/cloudkms.serviceAgent`,
  `roles/monitoring.notificationServiceAgent` and `roles/logging.serviceAgent` shows no
  `cloudkms.cryptoKeyVersions.useToSign` (otherwise M2's statement does not hold, and the maintainer decides).
- **491** ⬜ *The first run* — after the merge, `check-play-signing` by hand on `main` passes all 14 rows; a refusal
  for the consumer project triggers §5's fallback, a refusal of `orgpolicy.policy.get` §2's.
- **492** ⬜ *The schedule* — the first Saturday's run started by `schedule` passes.

## Responses to the spec review (round 1)

1. HIGH, failure mail: addressed by the maintainer's choice; M10 corrected (the mail goes to the agent account,
   accepted), R3.3, §5 and §7 reworded, the option of disabling and enabling in §7 as a MAY.
2. Forbidden list: §4 step 4 tests it before the merge; §3 pins the constant in the test. *(Round 4: the list is
   gone with M13.)*
3. AC3: cites check-play-signing AC4 as play-signing-organisation AC5 amends it.
4. `testIamPermissions`: added to §2; its failures give the `ApiError` reason; R2.5 "where the call needs one".
   *(Round 4: gone with M13.)*
5. Check 490: the three organisation roles added.
6. `changes.sh`: extended (M11); §1, §5, §7, AC4 and AC7 adjusted.
7. `spec.rules` and the empty case specified; the name uses the project number.
8. §4's last paragraph reworded.
9. §2 names the after-merge change and the super admin's update steps.
10. The fallback names the `x-goog-user-project` header.
- Process: M2–M5 and M7–M10 confirmed by the maintainer; the decision log cites his answers.

## Responses to the spec review (round 2)

1. MEDIUM, exposure: §7 updates *What the log shows* and adds the exposure sentence; AC5 extended. Recorded as a
   fact of the design (T4), not as a maintainer decision.
2. `ApiError.status`: added to §3 *Failures*.
3. Workflow file: §6 reads it as text and fixes the lines; §5 fixes the `if:` spelling with `${{ }}`.
4. Propagation: §4 step 3 says to wait two minutes and repeat.
5. No organisation: §3 gives the own-rights detail; R2.6 aligned.
6. Date: 2026-12-29.

## Responses to the spec review (round 3)

1. MEDIUM, 403 reason: §3 *Failures* keeps Google's message (`str(error)`) and appends the permission; §6's test
   asserts both.
2. Old-state texts: §7 replaces *The check can only read* and *What it does*, §5 the header comment's "whose only
   role"; AC5 extended.
3. Heading: §3 *No organisation* says a skipped row is neither failed nor subtracted from 14.

## Responses to the spec review (round 4)

1. HIGH, the Organizations API does not support identity federation: addressed by the maintainer's choice of a
   fifth option, (e) with (b), recorded as M12 and M13 ("agreed", 2026-12-30). The check reads everything as a
   key-less service account that only the pool can impersonate; the direct calls and M3 stand; the organisation's
   `testIamPermissions`, `ORGANIZATION_FORBIDDEN` and the old step 4 are removed. §2 cites Google's limitations
   page. New: §4's configuration and the `apply` from the branch as step 1, §5's token step, the changed project
   rows (T5), §6's tests, §7's texts, check 490, R1, R2.3, R2.4, AC3–AC5.
2. NIT, the Org Policy URLs: spelled out in §2 without the `constraints/` prefix; §6 asserts the two URLs.
3. NIT, the custom-role fallback: §2 says all three permissions are `SUPPORTED` and that the super admin stops and
   the maintainer decides if one is refused; the after-merge fallback stays.
4. NIT, blank lines: §6 counts the non-blank lines up to the next line that starts without a space.

## Responses to the spec review (round 5)

1. MEDIUM, the configuration test: §6 states what `test_the_roles_are_bound_only_where_they_should_be` asserts
   afterwards, as the review proposed; the signing pool's assertions stay.
2. NIT, old-state texts: §5 lists the replacements of the auth step's comment, `settings`' docstring and the
   project-policy detail, and says that `settings` writes `service_account=` only when `GITHUB_OUTPUT` is set; §6
   tests both cases; AC5 names the three texts.
