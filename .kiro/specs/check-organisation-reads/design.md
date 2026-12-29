# KeltKey — Design: check-organisation-reads, the check of the Play signing setup also reads the organisation

Related: [requirements](requirements.md) ("R*n*") · [spec conventions](../../steering/keltkey-specs.md) · [workflow rules](../../steering/keltkey-workflows.md) · [check-play-signing design](../check-play-signing/design.md) · [play-signing-organisation design](../play-signing-organisation/design.md)

**Citation style.** This spec's maintainer decisions are **M1–M10**, its proposals **T1–T5**. Decisions of earlier
specs are qualified with their spec folder name; so is the first citation in a comment
(`check-organisation-reads M4`).

## 0. Decision log

### Maintainer decisions

| # | Strength | Decision | Overrules |
|---|---|---|---|
| M1 | MAY | **Two roles.** `playSigningChecker` stays the project's custom role under OpenTofu. A new custom role at the organisation, `playSigningOrganizationChecker`, holds the organisation reads; the super admin creates it and binds it to the check pool's principal set by hand. The reviewer account's roles stay as they are. | **play-signing-organisation M19**, as far as the check has no row for the organisation's policy and reads only the project |
| M2 | MAY | **Who can sign follows from the allow-lists:** at the organisation no allow-listed role holds the signing permission (the row asserts the check role's exact permissions); in the project only the signing pool and the project's single owner can sign (the existing rows). A missing owner, any other signer or a Google service agent that can sign fails. No secret names the owner. | — |
| M3 | MAY | **No Cloud Asset Inventory and no Policy Analyzer.** Everything is read directly: the organisation's IAM policy, the organisation policies, the organisation role's definition. No `cloudasset.googleapis.com`, no analysis permission. | — |
| M4 | MAY | **The organisation's IAM policy is checked against an allow-list** (R2.1); any role or member not on it fails the row. | — |
| M5 | MAY | **The organisation policies row checks exactly `iam.disableServiceAccountKeyCreation` and `iam.disableServiceAccountKeyUpload`.** The managed constraints are not checked by name. If Google retires the legacy names, the row fails and the documentation follows. | — |
| M6 | MAY | **A weekly schedule:** Saturdays 04:38 UTC (`38 4 * * 6`). | **check-play-signing M6**, as far as the check runs by hand only |
| M7 | MAY | **A scheduled run where the check is not set up is skipped** and does not fail; a run started by hand fails as today. | — |
| M8 | MAY | **The row *The check's own rights* covers the organisation:** `testIamPermissions` on the organisation shows no right to change there, and the row asserts the organisation role's exact permissions. | — |
| M9 | MAY | **`playSigningChecker` does not change** (24 reads). Only if the first real call is refused for a consumer-project reason does `serviceusage.services.use` go into it (§5, check 491). | — |
| M10 | MAY | **Kept proposals:** the new rows are skipped without `PLAY_SIGNING_ORGANIZATION`; an unreadable organisation fails the row with the permission named; the super admin's order of §4; no new secret; GitHub's failure mail of a scheduled run goes to whoever last changed the schedule. | **check-play-signing M10**, as far as GitHub mails a failed scheduled run |

### Proposals

| # | Decision | Where |
|---|---|---|
| T1 | The role's three permissions and the APIs. | §2 |
| T2 | The rows, their texts and the organisation's forbidden list. | §3 |
| T3 | The workflow's trigger and skip condition. | §5 |
| T4 | The failure mail of a scheduled run (R3.3). | §5 |
| T5 | Documentation and checks 490–492. | §7, §8 |

### Kept

check-play-signing M3 (MUST NOT: no right to sign or change, now at the organisation too) and M13 (MUST),
play-signing-organisation M24 and M25 (MUST NOT) hold unchanged. Every other decision of check-play-signing and
play-signing-organisation that the table does not overrule holds.

## 1. Files

`.github/workflows/check-play-signing.yml`, `.github/workflows/check-play-signing/check.py`,
`.github/workflows/check-play-signing/check-test.py`, `TECHNICAL.md`, `TESTS.md`, this spec. Nothing under
`infra/`, `.github/actions/` or `.github/workflows/tests/`.

## 2. The role and the APIs (T1)

`organizations/‹org_id›/roles/playSigningOrganizationChecker`, stage GA, exactly:

| Permission | For | Call (Google's REST reference) |
|---|---|---|
| `resourcemanager.organizations.getIamPolicy` | the organisation's IAM policy | `POST https://cloudresourcemanager.googleapis.com/v1/organizations/‹org_id›:getIamPolicy`, body `{"options": {"requestedPolicyVersion": 3}}` |
| `orgpolicy.policy.get` | the effective organisation policies | `GET https://orgpolicy.googleapis.com/v2/projects/‹project_id›/policies/‹constraint›:getEffectivePolicy` |
| `iam.roles.get` | the role's own definition | `GET https://iam.googleapis.com/v1/organizations/‹org_id›/roles/playSigningOrganizationChecker` |

`testIamPermissions` on the organisation needs no permission. The Org Policy reference names
`orgpolicy.policies.get` for `getEffectivePolicy`; Google's permission list has no such permission, and
*Organization Policy Viewer* grants the reads with `orgpolicy.policy.get`. If `gcloud iam roles create` rejects
`orgpolicy.policy.get`, or the call is refused naming another permission, that permission replaces it (check 490).

The organisation policies are read as the project's effective policy: it includes the organisation's policy and
any override on the project; the role is inherited by the project. `orgpolicy.googleapis.com` and
`cloudresourcemanager.googleapis.com` are already in `local.services`; no API is added.

## 3. The rows (T2)

Two new rows after *The project's organisation*: **The organisation's IAM policy** and **The organisation
policies**; 14 rows in all. Each runs whatever another row returned.

**The organisation's IAM policy** passes when the bindings are exactly:
- `roles/resourcemanager.organizationAdmin`: one `user:` member, in `PLAY_SIGNING_ORGANIZATION_DOMAIN` (any case);
- `roles/iam.securityReviewer` and `roles/orgpolicy.policyViewer`: the reviewer's account (`play-signing-reviewer@‹project_id›.iam.gserviceaccount.com`), each once;
- `organizations/‹org_id›/roles/playSigningOrganizationChecker`: the check's principal set, as in the project row;

no binding has a condition, and no other role or member appears. A reason names the role and the member's type
(`member_type`), a service account by its address, never a person's address: for example "the role
roles/billing.creator is granted to a member of type domain", "roles/resourcemanager.organizationAdmin has 2 user
members, not one". The detail of a pass: "the super admin (a user account of the organisation's domain), the
reviewer's two roles, `playSigningOrganizationChecker` for the check pool". Audit configurations are not checked.

**The organisation policies** passes when, for each of the two constraints, the effective policy has a rule with
`enforce: true` and no condition and no rule with `enforce: false`. Reason: "iam.disableServiceAccountKeyUpload is
not enforced for the project".

**The check's own rights** adds, with an organisation:
- `testIamPermissions` on the organisation with `resourcemanager.organizations.setIamPolicy`, `orgpolicy.policy.set`,
  `orgpolicy.policies.create`, `orgpolicy.policies.update`, `orgpolicy.policies.delete`, `iam.roles.create`,
  `iam.roles.update`, `iam.roles.delete`, `iam.roles.undelete`, `resourcemanager.projects.create`,
  `resourcemanager.folders.create`; any returned permission is a reason. The signing permission needs no
  organisation entry: the existing call on the key reports inherited rights too. A permission that Google rejects as
  invalid for an organisation is removed from the list in the implementation, and the test keeps the list.
- the role's definition: `includedPermissions` equal to the three of §2, `deleted` not true, else a reason naming
  the difference.

**No organisation** (`PLAY_SIGNING_ORGANIZATION` empty): the two rows show `➖` and "skipped, no organisation",
and the own-rights row asks only the project's resources and says so in its detail. A skipped row is not failed;
the heading counts only failed rows.

**Failures.** An HTTP 403 makes the row's reason the call, the status and "the check's identity lacks
‹permission› at the organisation: the super admin's steps in TECHNICAL.md, Checking the Google Cloud setup" with
the permission of §2. Any other failure is the existing `ApiError` reason. Nothing is retried.

## 4. The super admin's steps

Placeholders only (M25). Before the merge, in this order; none of them sends a mail (they change the
organisation):

1. `gcloud organizations add-iam-policy-binding ‹org_id› --member=user:‹super admin› --role=roles/iam.organizationRoleAdmin`
2. `gcloud iam roles create playSigningOrganizationChecker --organization=‹org_id› --title="Play signing organization checker" --stage=GA --permissions=resourcemanager.organizations.getIamPolicy,orgpolicy.policy.get,iam.roles.get`
3. `gcloud organizations add-iam-policy-binding ‹org_id› --member=principalSet://iam.googleapis.com/projects/‹project_number›/locations/global/workloadIdentityPools/github-check/attribute.repository_id/‹repository_id› --role=organizations/‹org_id›/roles/playSigningOrganizationChecker`
4. Step 1 with `remove-iam-policy-binding`.

Then merge and start the check by hand on `main` (check 491). A check run between steps 1 and 4 fails the
organisation's row on the temporary role, which is intended.

## 5. The workflow (T3, T4)

`on:` gets `schedule: - cron: "38 4 * * 6"` next to `workflow_dispatch`. The job `check` gets the condition
`github.event_name != 'schedule' || vars.PLAY_SIGNING_CHECK_PROVIDER != ''`: a scheduled run where the check is
not set up shows the job as skipped, requests no token and is not a failure (M7). A scheduled run is on `main`,
so *Check the settings* and the pool's condition accept it; it needs no input. The header comment says it runs by
hand and every Saturday, and that a failure is the failed run, which GitHub mails to whoever last changed the
schedule. The summary and the log of a scheduled run are public like every run's; they hold rows and counts only.

A scheduled run can overlap an `apply` and then show pending changes; the documentation says to start it again.

**Fallback of M9.** If the first run's organisation calls, or an existing call, are refused with a reason about
the consumer project or `serviceusage.services.use` (check 491), `serviceusage.services.use` is added to
`playSigningChecker` in `infra/play-signing/main.tf` and `TECHNICAL.md`'s list, in a new change.

## 6. Tests (`check-test.py`)

Unit tests with the replaced `http` function, as today:
- a healthy organisation passes all 14 rows;
- the IAM row fails for each of: a `domain:` creator role, a temporary role of the super admin, a second
  `organizationAdmin` user, an `organizationAdmin` user outside the domain, a reviewer role missing or a third one,
  a custom role, a conditional binding, the check role missing; no reason contains a `user:` address;
- the policies row fails for each constraint not enforced, enforced with a condition, or with `enforce: false`;
- own rights fail for a granted organisation permission and for a role with one permission more, one less, or
  `deleted`;
- without `PLAY_SIGNING_ORGANIZATION`: the two rows are `➖`, no organisation URL is called, the run passes;
- a 403 on each organisation call fails only its row and names the permission; the other rows run;
- every new call uses its documented method (§2);
- the workflow file: `on:` is exactly `workflow_dispatch` and the one cron, and the job's condition is §5's.

## 7. Documentation (T5)

`TECHNICAL.md`, *Checking the Google Cloud setup*: the second role with its three permissions; the steps of §4;
the two new rows and the extended own-rights row in the table; their failures; that it runs every Saturday at
04:38 UTC as well as by hand, that GitHub turns off scheduled workflows of a public repository after 60 days
without activity (turn it on again under *Actions*), and that GitHub mails a failed scheduled run to whoever last
changed the schedule; "Nothing else is notified" is replaced. *The organisation*: the check's role among the
organisation's roles. The workflows paragraph: "started by hand" becomes "by hand and weekly". Current state only.

## 8. Checks (T5)

- **490** ⬜ *The organisation role* — after §4, `gcloud iam roles describe playSigningOrganizationChecker
  --organization=‹org_id›` lists exactly the three permissions; `gcloud organizations get-iam-policy ‹org_id›`
  shows it only for the check's principal set and no `roles/iam.organizationRoleAdmin`; `gcloud iam roles describe`
  of `roles/editor`, `roles/cloudkms.serviceAgent`, `roles/monitoring.notificationServiceAgent` and
  `roles/logging.serviceAgent` shows no `cloudkms.cryptoKeyVersions.useToSign` (otherwise M2's statement does not
  hold, and the maintainer decides).
- **491** ⬜ *The first run* — after the merge, `check-play-signing` by hand on `main` passes all 14 rows; a refusal
  for the consumer project triggers §5's fallback.
- **492** ⬜ *The schedule* — the first Saturday's run started by `schedule` passes.
