# KeltKey — Design: check-organisation-reads, the check of the Play signing setup also reads the organisation

Related: [requirements](requirements.md) ("R*n*") · [spec conventions](../../steering/keltkey-specs.md) · [workflow rules](../../steering/keltkey-workflows.md) · [check-play-signing design](../check-play-signing/design.md) · [play-signing-organisation design](../play-signing-organisation/design.md)

**Citation style.** This spec's maintainer decisions are **M1–M11**, its proposals **T1–T4**. Decisions of earlier
specs are qualified with their spec folder name; so is the first citation in a comment
(`check-organisation-reads M4`).

## 0. Decision log

### Maintainer decisions

The maintainer gave M1 ("Two is it then") and M6 in the workflow's chat, M2–M5 and M7–M10 as answers to the
orchestrator's questions (2026-12-29: "1 a", "yes please", "4 agreed", "5 … these should be checked", "6 agreed",
"7 Saturday 04:38 UTC, so I have time over the weekend to analyze security issues", "8 agreed", "yes please"), and
the correction of M10 and M11 on the spec review (2026-12-29).

| # | Strength | Decision | Overrules |
|---|---|---|---|
| M1 | MAY | **Two roles.** `playSigningChecker` stays the project's custom role under OpenTofu. A new custom role at the organisation, `playSigningOrganizationChecker`, holds the organisation reads; the super admin creates it and binds it to the check pool's principal set by hand. The reviewer account's roles stay as they are. | **play-signing-organisation M19**, as far as the check has no row for the organisation's policy and reads only the project |
| M2 | MAY | **Who can sign follows from the allow-lists:** at the organisation no allow-listed role holds the signing permission (the row asserts the check role's exact permissions); in the project exactly the signing pool and the project's single owner can sign (the existing rows). A missing owner, any other signer or a Google service agent that can sign fails. No secret names the owner. | — |
| M3 | MAY | **No Cloud Asset Inventory and no Policy Analyzer.** Everything is read directly: the organisation's IAM policy, the organisation policies, the organisation role's definition. No `cloudasset.googleapis.com`, no analysis permission. | — |
| M4 | MAY | **The organisation's IAM policy is checked against an allow-list** (R2.1); any role or member not on it, a custom role that can sign included, fails the row. | — |
| M5 | MAY | **The organisation policies row checks exactly `iam.disableServiceAccountKeyCreation` and `iam.disableServiceAccountKeyUpload`**, the two the maintainer set. The managed constraints are not checked by name. If Google retires the legacy names, the row fails and the documentation follows. | — |
| M6 | MAY | **A weekly schedule:** Saturdays 04:38 UTC (`38 4 * * 6`). | **check-play-signing M6**, as far as the check runs by hand only |
| M7 | MAY | **A scheduled run where the check is not set up is skipped** and does not fail; a run started by hand fails as today. | — |
| M8 | MAY | **The row *The check's own rights* covers the organisation:** `testIamPermissions` on the organisation shows no right to change there, and the row asserts the organisation role's exact permissions. | — |
| M9 | MAY | **`playSigningChecker` does not change** (24 reads). Only if the first real call is refused for a consumer-project reason does `serviceusage.services.use` go into it (§5, check 491). | — |
| M10 | MAY | **Kept proposals, corrected:** the new rows are skipped without `PLAY_SIGNING_ORGANIZATION`; an unreadable organisation fails the row with the permission named; the super admin's order of §4; no new secret. GitHub mails a failed scheduled run to the account that last changed the `cron` line or last enabled the workflow; here that is the agent account, whose mails reach the maintainer's mailbox, which he accepts. `TECHNICAL.md` MAY describe the option of disabling and enabling the workflow so that the mail goes to the maintainer's own account. | **check-play-signing M10**, as far as GitHub mails a failed scheduled run |
| M11 | MAY | **`tests/changes.sh` also runs `check-test.py` for a change of `check-play-signing.yml`.** | — |

### Proposals

| # | Decision | Where |
|---|---|---|
| T1 | The role's three permissions and the APIs. | §2 |
| T2 | The rows, their texts and the organisation's forbidden list. | §3 |
| T3 | The workflow's trigger and skip condition. | §5 |
| T4 | Documentation and checks 490–492. | §7, §8 |

### Kept

check-play-signing M3 (MUST NOT: no right to sign or change, now at the organisation too) and M13 (MUST),
play-signing-organisation M24 and M25 (MUST NOT) hold unchanged. Every other decision of check-play-signing and
play-signing-organisation that the table does not overrule holds.

## 1. Files

`.github/workflows/check-play-signing.yml`, `.github/workflows/check-play-signing/check.py`,
`.github/workflows/check-play-signing/check-test.py`, `.github/workflows/tests/changes.sh`, `TECHNICAL.md`,
`TESTS.md`, this spec. Nothing under `infra/` or `.github/actions/`.

## 2. The role and the APIs (T1)

`organizations/‹org_id›/roles/playSigningOrganizationChecker`, stage GA, exactly:

| Permission | For | Call (Google's REST reference) |
|---|---|---|
| `resourcemanager.organizations.getIamPolicy` | the organisation's IAM policy | `POST https://cloudresourcemanager.googleapis.com/v1/organizations/‹org_id›:getIamPolicy`, body `{"options": {"requestedPolicyVersion": 3}}` |
| `orgpolicy.policy.get` | the effective organisation policies | `GET https://orgpolicy.googleapis.com/v2/projects/‹project_number›/policies/‹constraint›:getEffectivePolicy` |
| `iam.roles.get` | the role's own definition | `GET https://iam.googleapis.com/v1/organizations/‹org_id›/roles/playSigningOrganizationChecker` |
| — (none) | the check's rights at the organisation | `POST https://cloudresourcemanager.googleapis.com/v1/organizations/‹org_id›:testIamPermissions`, body `{"permissions": [...]}` |

The Org Policy reference names `orgpolicy.policies.get` for `getEffectivePolicy`; Google's permission list has no
such permission, and *Organization Policy Viewer* grants the reads with `orgpolicy.policy.get`. If
`gcloud iam roles create` rejects `orgpolicy.policy.get` (§4 step 2), the permission it names instead replaces it
in the role, the constant, the test and `TECHNICAL.md`, in this pull request before the merge. A refusal of the
call itself shows only at check 491, after the merge; then a new change replaces the permission in the constant,
the test and `TECHNICAL.md`, and the super admin runs §4 step 1,
`gcloud iam roles update playSigningOrganizationChecker --organization=‹org_id› --permissions=‹the three›`, and
§4 step 5.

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

**The organisation policies** passes when, for each of the two constraints, the response's `spec.rules` holds at
least one rule `{"enforce": true}` without `condition` and no rule with `"enforce": false`. A missing `spec` or
empty `rules` counts as not enforced. Reason: "iam.disableServiceAccountKeyUpload is not enforced for the project".

**The check's own rights** adds, with an organisation:
- `testIamPermissions` on the organisation with the constant `ORGANIZATION_FORBIDDEN`:
  `resourcemanager.organizations.setIamPolicy`, `orgpolicy.policy.set`, `orgpolicy.policies.create`,
  `orgpolicy.policies.update`, `orgpolicy.policies.delete`, `iam.roles.create`, `iam.roles.update`,
  `iam.roles.delete`, `iam.roles.undelete`, `resourcemanager.projects.create`, `resourcemanager.folders.create`;
  any returned permission is a reason. The test asserts that the call sends exactly this constant. A permission
  that §4 step 4 finds invalid is removed from the constant, the test and `TECHNICAL.md` in this pull request
  before the merge. The signing permission needs no organisation entry: the existing call on the key reports
  inherited rights too.
- the role's definition: `includedPermissions` equal to the three of §2, `deleted` not true, else a reason naming
  the difference.

**No organisation** (`PLAY_SIGNING_ORGANIZATION` empty): the two rows show `➖` and "skipped, no organisation",
and the own-rights row asks only the project's resources; its detail is "no right to sign or change; the
organisation skipped, no organisation". The heading stays "failed, ‹failed› of 14 checks" or "passed"; a skipped
row is neither failed nor subtracted from 14.

**Failures.** An HTTP 403 (`error.status == 403`) of a call of §2 that needs a permission gives the reason
`str(error)` (the call, the status and Google's message, as for every `ApiError`), followed by "; the check's
identity needs ‹permission› at the organisation: the super admin's steps in TECHNICAL.md, Checking the Google
Cloud setup". Google's message stays in the reason because a 403 can also be a refused consumer project or a
disabled service (§5's fallback) or name another permission (§2's fallback). A 403 or any other failure of the organisation's
`testIamPermissions`, and any other failure of the other calls, gives the existing `ApiError` reason, without a
permission. Nothing is retried. `ApiError` gets an attribute `status`: the HTTP status, or `None` for a network
or JSON failure; a row turns a 403 into the permission reason by `error.status == 403`, not by parsing the message.

## 4. The super admin's steps

Placeholders only (M25). Before the merge, in this order; none of them sends a mail (they change the
organisation):

1. `gcloud organizations add-iam-policy-binding ‹org_id› --member=user:‹super admin› --role=roles/iam.organizationRoleAdmin`
2. `gcloud iam roles create playSigningOrganizationChecker --organization=‹org_id› --title="Play signing organization checker" --stage=GA --permissions=resourcemanager.organizations.getIamPolicy,orgpolicy.policy.get,iam.roles.get`
   If it is refused with `PERMISSION_DENIED` right after step 1, wait two minutes and run it again (step 1's role
   takes time to take effect).
3. `gcloud organizations add-iam-policy-binding ‹org_id› --member=principalSet://iam.googleapis.com/projects/‹project_number›/locations/global/workloadIdentityPools/github-check/attribute.repository_id/‹repository_id› --role=organizations/‹org_id›/roles/playSigningOrganizationChecker`
4. The forbidden list is valid at the organisation (no permission needed):
   ```sh
   curl -sS -X POST -H "Authorization: Bearer $(gcloud auth print-access-token)" -H "Content-Type: application/json" \
     https://cloudresourcemanager.googleapis.com/v1/organizations/‹org_id›:testIamPermissions \
     -d '{"permissions": [‹the 11 of ORGANIZATION_FORBIDDEN, §3›]}'
   ```
   HTTP 200 means all are valid; a 400 names the invalid permission, which §3 then removes.
5. Step 1 with `remove-iam-policy-binding`.

The current check is unaffected by these steps. After the merge, a run while a temporary role of the super admin
exists fails *The organisation's IAM policy*, which is intended. After the merge the maintainer starts the check by
hand on `main` (check 491).

## 5. The workflow (T3)

`on:` gets `schedule: - cron: "38 4 * * 6"` next to `workflow_dispatch`. The job `check` gets the line
`if: ${{ github.event_name != 'schedule' || vars.PLAY_SIGNING_CHECK_PROVIDER != '' }}`, spelled exactly so: a scheduled run where the check is
not set up shows the job as skipped, requests no token and is not a failure (M7). A scheduled run is on `main`,
so *Check the settings* and the pool's condition accept it; it needs no input. The header comment says it runs by
hand and every Saturday, and that a failure is the failed run, which GitHub mails to the account that last changed
the `cron` line or last enabled the workflow; its "whose only role holds read permissions" becomes "whose two
roles, on the project and at the organisation, hold read permissions only". The summary and the log of a scheduled run are public like every
run's; they hold rows and counts only.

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
- the IAM row fails for each of: a `domain:` creator role, a temporary role of the super admin, a second
  `organizationAdmin` user, an `organizationAdmin` user outside the domain, a reviewer role missing or a third one,
  a custom role, a conditional binding, the check role missing; no reason contains a `user:` address;
- the policies row fails for each constraint not enforced, enforced with a condition, with `enforce: false`, or
  with no `spec` or empty `rules`;
- own rights fail for a granted organisation permission and for a role with one permission more, one less, or
  `deleted`; the organisation's `testIamPermissions` sends exactly `ORGANIZATION_FORBIDDEN`;
- without `PLAY_SIGNING_ORGANIZATION`: the two rows are `➖`, no organisation URL is called, the run passes;
- a 403 on each organisation call that needs a permission fails only its row, and the reason holds both Google's
  message from the fixture and the permission; a 403 of
  the organisation's `testIamPermissions` gives the `ApiError` reason; the other rows run;
- every new call uses its documented method (§2);
- the workflow file, read as text (the standard library has no YAML parser): the lines from `on:` up to the next
  top-level key are exactly `on:`, `  workflow_dispatch:`, `  schedule:`, `    - cron: "38 4 * * 6"`, and the job
  `check` holds §5's `if:` line.

`tests/changes.sh` has no test of its own; AC7 is shown by running it on the diffs.

## 7. Documentation (T4)

`TECHNICAL.md`, *Checking the Google Cloud setup*: the second role with its three permissions; the steps of §4;
the two new rows and the extended own-rights row in the table; their failures; that it runs every Saturday at
04:38 UTC as well as by hand, that GitHub turns off scheduled workflows of a public repository after 60 days
without activity (turn it on again under *Actions*), and that GitHub mails a failed scheduled run to the account
that last changed the `cron` line or last enabled the workflow. As an option (M10): to receive the mail on his own
account, the maintainer disables and enables the workflow under *Actions › check-play-signing*, with e-mail for
failed workflows on under *Settings › Notifications › Actions*, and repeats this after the 60-day disable or after
another account changes the schedule. "Nothing else is notified" is replaced. *The check can only read*: its
roles `playSigningChecker` on the project and `playSigningOrganizationChecker` at the organisation hold only read
permissions. *What it does*: "and nothing else" becomes "and `playSigningOrganizationChecker` at the organisation
(three reads, see below), and nothing else". *The organisation*: the check's role
among the organisation's roles. The workflows paragraph: "started by hand" becomes "by hand and weekly", and the
`check-play-signing` test job also runs when `check-play-signing.yml` changed. *What the log shows*: "the roles of
the project's and the organisation's policies and the e-mail addresses of service accounts", and the sentence "The
check's identity can read the organisation's IAM policy, which names the super admin, as it can read the project's,
which names the owner. The check prints neither. A changed `check.py` on `main` could print them, which is
information, not a right to change anything." Current state only.

## 8. Checks (T4)

- **490** ⬜ *The organisation role* — after §4, `gcloud iam roles describe playSigningOrganizationChecker
  --organization=‹org_id›` lists exactly the three permissions; step 4 returned HTTP 200 (or the invalid
  permission was removed); `gcloud organizations get-iam-policy ‹org_id›` shows the role only for the check's
  principal set and no `roles/iam.organizationRoleAdmin`; `gcloud iam roles describe` of
  `roles/resourcemanager.organizationAdmin`, `roles/iam.securityReviewer`, `roles/orgpolicy.policyViewer`,
  `roles/editor`, `roles/cloudkms.serviceAgent`, `roles/monitoring.notificationServiceAgent` and
  `roles/logging.serviceAgent` shows no `cloudkms.cryptoKeyVersions.useToSign` (otherwise M2's statement does not
  hold, and the maintainer decides).
- **491** ⬜ *The first run* — after the merge, `check-play-signing` by hand on `main` passes all 14 rows; a refusal
  for the consumer project triggers §5's fallback, a refusal of `orgpolicy.policy.get` §2's.
- **492** ⬜ *The schedule* — the first Saturday's run started by `schedule` passes.

## Responses to the spec review (round 1)

1. HIGH, failure mail: addressed by the maintainer's choice; M10 corrected (the mail goes to the agent account,
   accepted), R3.3, §5 and §7 reworded, the option of disabling and enabling in §7 as a MAY.
2. Forbidden list: §4 step 4 tests it before the merge; §3 pins the constant in the test.
3. AC3: cites check-play-signing AC4 as play-signing-organisation AC5 amends it.
4. `testIamPermissions`: added to §2; its failures give the `ApiError` reason; R2.5 "where the call needs one".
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
4. Propagation: §4 step 2 says to wait two minutes and repeat.
5. No organisation: §3 gives the own-rights detail; R2.5 aligned.
6. Date: 2026-12-29.

## Responses to the spec review (round 3)

1. MEDIUM, 403 reason: §3 *Failures* keeps Google's message (`str(error)`) and appends the permission; §6's test
   asserts both.
2. Old-state texts: §7 replaces *The check can only read* and *What it does*, §5 the header comment's "whose only
   role"; AC5 extended.
3. Heading: §3 *No organisation* says a skipped row is neither failed nor subtracted from 14.
