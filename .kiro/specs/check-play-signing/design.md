# KeltKey — Design: check-play-signing, a check of the Google Cloud setup of the Play upload signing

Related: [requirements](requirements.md) ("R*n*") · [tasks](tasks.md) · [spec conventions](../../steering/keltkey-specs.md) · [workflow rules](../../steering/keltkey-workflows.md) · [docs rules](../../steering/keltkey-docs.md) · [cloud-hsm-signing design](../cloud-hsm-signing/design.md)

**Citation style.** This spec's maintainer decisions are **M1–M15**, its proposals **T1–T8** and **T10–T12**. Decisions of earlier
specs are qualified with their spec folder name. In the workflow, the script, the configuration and the comments of
this change, the first citation in a comment is qualified (`check-play-signing M7`).

## 0. Decision log

### Maintainer decisions

A MAY is a decision the maintainer stated or confirmed without a keyword; this design follows it and it binds no
later change. A SHOULD is followed unless a stated reason requires otherwise. A MUST or MUST NOT is checked
strictly; §12 says how.

| # | Strength | Decision | Overrules |
|---|---|---|---|
| M1 | SHOULD | **A check workflow for the Google Cloud setup of the Play upload signing.** It uses the workflow's own credentials only: GitHub's OIDC token exchanged through Workload Identity Federation; no service account, no key, no secret. | — |
| M2 | MAY | **It checks with a plan only:** OpenTofu in plan mode validates that no changes are pending. The plan runs with `-lock=false`. | — |
| M3 | MUST NOT | **The check's identity has a right to sign or to change anything.** Its read-only role has only the permissions the plan and the assertions need; never `cloudkms.cryptoKeyVersions.useToSign`, never a write permission; the check never applies. | — |
| M4 | MAY | **Explicit assertions in addition to the plan,** through Google Cloud's REST API: the key (protection level HSM, exactly one enabled version, not imported); the key ring's policy is exactly the one binding; the key's own policy is empty; the project's policy grants roles only to the owner and to Google's service agents and holds the KMS audit config; the project has no service account; each Workload Identity pool holds exactly its one expected provider, with the expected attribute condition and attribute mapping; the key ring holds exactly the one key. | — |
| M5 | MAY | **The values stay unmasked** in the logs: the project number and ids may appear as they do in the signing workflow's logs; the logs print no more than needed. | — |
| M6 | MAY | **Trigger: by hand only** (`workflow_dispatch`); no schedule and no push trigger. | — |
| M7 | MAY | **The check has its own pool `github-check` with one provider,** whose attribute condition is the repository id plus `job_workflow_ref` equal to `‹owner›/‹name›/.github/workflows/check-play-signing.yml@refs/heads/main`. No environment: no new environment is created and the check job runs in none. The read-only role is bound to a principal of that pool only. | **cloud-hsm-signing T8** and its design §6.2, as far as the configuration has one pool with one provider, one custom role and no IAM resource besides the key ring's binding and the audit configuration; **cloud-hsm-signing design §6.2**, as far as only principals with a basic role on the project can read the state bucket; **cloud-hsm-signing design §16**, row M3, static check, as far as there is no other `*_iam_member`, and right column, as far as the project grants roles only to the owner and service agents; **cloud-hsm-signing M18**, as far as `sign` is the only job of the repository with `id-token: write`: the job `check` of `check-play-signing.yml` has it too, and `sign` stays the only job of `prepare-play-hsm.yml` with it |
| M8 | MAY | **The signing pool is renamed from `github` to `play-signing`.** The value of the repository variable `PLAY_UPLOAD_HSM_PROVIDER` changes to the new provider's name; the variable keeps its name. The signing provider's attribute mapping and the signing role stay as they are, only in the new pool; its condition stays as it is except for the environment's name (M14). | **cloud-hsm-signing design §6.1** (T8), as far as the default of `pool_id` is `github` |
| M9 | MUST | **The changeover keeps signing working and leaves no window in which a second provider can sign.** The old pool is removed after the new one has signed; the old pool's id is not reused. | — |
| M10 | MAY | **A failure is only a failed run with the reasons in the job summary;** no notification. | — |
| M11 | MAY | **Forks need not set the check up;** it is optional and documented as such. The workflow is not skipped for them beyond not being started. | — |
| M12 | MAY | **A change of the configuration is pushed on its branch first and applied from there before the merge.** The order in the docs and in the pull request body: apply from the branch, merge, then start the check by hand. | — |
| M13 | MUST | **The check can read the state object;** otherwise `tofu plan` fails. | — |
| M14 | MAY | **The signing environment is renamed from `google-play` to `play-signing`.** The maintainer creates the environment `play-signing` with the protection rules of `google-play` (required reviewer the team `keltkey-maintainers`, deployment branches `main` and `diagnostic/*`, administrators cannot bypass) and deletes `google-play` afterwards; the agent does neither. The job `sign` of `prepare-play-hsm.yml` uses `environment: play-signing`, and the signing provider in the pool `play-signing` admits `assertion.environment == "play-signing"`. The old provider in the pool `github` keeps `google-play` until it is destroyed. The documentation and the assertions name `play-signing`; `TESTS.md` and the merged specs keep `google-play` as history. | **play-release-build M6** and **prepare-play M3**, as far as the environment is named `google-play`; **cloud-hsm-signing M3**, as far as Google Cloud accepts a token only with the environment `google-play`; **cloud-hsm-cleanup M4** and **M10**, as far as the environment and its texts are named `google-play`; **play-release-build M12**, as far as the one-time setup creates the environment `google-play` |
| M15 | MAY | **The order of the changeover** (§9): the first release with the HSM key (check 452) before it; create the environment `play-signing`; the targeted create-only `apply` from the branch; the trial signing run on a branch `diagnostic/‹topic›` created from the pull request's branch, with `PLAY_UPLOAD_HSM_PROVIDER` naming the new provider; that variable and the merge together, with no release on `main` possible between them; after the merge, the full `apply` that destroys the old pool, its provider and its binding; deleting the environment `google-play`; then starting the check. | — |

### Proposals (technical decisions, not confirmed by the maintainer)

| # | Decision | Overrules | Where |
|---|---|---|---|
| T1 | **The workflow** `check-play-signing.yml`: one job `check`, steps as §5.1. | — | §5 |
| T2 | **Names:** pool `play-signing` and `github-check`, provider `github-actions` in each, role `playSigningChecker`, repository variables `PLAY_SIGNING_CHECK_PROVIDER` and `PLAY_SIGNING_STATE_BUCKET`, the resource addresses of §4.2. | — | §4 |
| T3 | **The role's permissions** as §4.3, bound once on the project. Every permission is a read permission from the explicit list of §4.3; the rule is the list, not a pattern of endings, because the Google provider reads a pool's attestation rules with `iam.workloadIdentityPools.getAttestationRules`, a read permission that ends in no `.get`, `.list` or `.getIamPolicy`. | — | §4.3 |
| T4 | **The principal** of the binding: the check pool's `principalSet` of the repository id. | — | §4.2 |
| T5 | **The plan's inputs** derived from the repository variables and the run's repository (§5.2); the state bucket's location read from the bucket. | — | §5.2 |
| T6 | **The assertions** as §6, each REST call with the HTTP method Google documents for it, among them the check's own rights by `testIamPermissions`; every assertion runs. | — | §6 |
| T7 | **The job summary and the messages** as §7. | — | §7 |
| T8 | **The script** `check.py` (Python 3 standard library) with the subcommands `settings` and `check`, and its test `check-test.py`. | — | §5, §10 |
| T10 | **Documentation** as §8. | — | §8 |
| T11 | **Manual checks** 464–470 (§11). | — | §11 |
| T12 | **Facts** as §13. | — | §13 |

### Decisions of earlier specs this spec keeps

Every decision of cloud-hsm-signing, cloud-hsm-cleanup, drop-run-base and certificate-by-state that the tables above
do not overrule holds unchanged, with its strength; among them the MUSTs cloud-hsm-signing M1, M3 (with its
exception for the project's owner, M33), M4, M29, and M32 (the `import` blocks work in both tools), and M10 (plain
HCL, CI checks OpenTofu), M16 (no service account) and M17 (the configuration grants the signing right to no
person). In `prepare-play-hsm.yml` only the environment's name changes (M14); `.github/actions/sign-bundle-hsm/` does
not change.

prepare-play M3 and play-release-build M6 (MUST) hold for the environment `play-signing` (M14): its deployment
branches are `main` and `diagnostic/*`, its required reviewer is the team `keltkey-maintainers`, and the job `sign`
of `prepare-play-hsm.yml` is the only job that names it.

cloud-hsm-signing M3 is kept for every principal that can use the key: only the signing provider's tokens reach a
principal with a right on the key ring or the key. The check provider (M7) issues tokens whose principal has only
`playSigningChecker` on the project, whose permissions are only the read permissions listed in §4.3 (its
`cloudkms.*` permissions are `get`, `list` and `getIamPolicy` ones), so it can neither sign with the key nor change it (M3 of this spec). M3's sentence "Google
Cloud accepts a token only when … the environment … match", applied to every principal the
configuration binds, is read in this sense, with the environment `play-signing` (M14): the check's tokens are
accepted, but cannot use the key.

## 1. Overview

```
maintainer: Actions › check-play-signing › Run workflow, on main
  │
check (no environment; contents: read, id-token: write)
  checkout → check.py settings (variables, ref main) → setup-opentofu → google-github-actions/auth
    (GitHub OIDC token → STS → pool github-check, provider github-actions: repository id + job_workflow_ref
     …/check-play-signing.yml@refs/heads/main → federated token with the role playSigningChecker)
  → check.py check:
       tofu init (state bucket, -lockfile=readonly) → tofu plan -lock=false -detailed-exitcode → no changes?
       REST assertions (§6) → job summary → exit 0 when everything passed, else 1
```

The check exchanges the job's OIDC token through a pool of its own. The signing role is bound to a principal of
the signing pool, which names that pool, so no token of the check pool can ever fall under it, whatever the check
provider maps. The check's own role, bound on the project, holds only the read permissions listed in §4.3.

**Technology stack (locked).** GitHub Actions YAML; Python 3.8+ standard library (`json`, `os`, `re`, `subprocess`,
`sys`, `urllib`, `pathlib`) for `check.py` and `check-test.py` (`unittest`); OpenTofu 1.13.13 with the provider
`hashicorp/google` of the committed lock file; `google-github-actions/auth` v3.1.0 and
`opentofu/setup-opentofu` v2.0.2 at the SHAs already pinned in the repository; `actions/checkout` v7 at its pinned
SHA. Google Cloud: IAM Workload Identity Federation, STS, Cloud KMS, Resource Manager, IAM, Cloud Storage, Service
Usage REST APIs v1. HCL for OpenTofu and Terraform as before.

## 2. Files

| File | Change |
|---|---|
| `.github/workflows/check-play-signing.yml` | new (§5) |
| `.github/workflows/check-play-signing/check.py`, `check-test.py` | new, mode `755` (§5, §6, §7, §10.1) |
| `infra/play-signing/main.tf` | the signing pool's resources under new addresses, the check pool, provider, role and binding, comments (§4.2) |
| `infra/play-signing/variables.tf` | `pool_id` default `play-signing`; new `check_pool_id`, `check_provider_id` (§4.1) |
| `infra/play-signing/outputs.tf` | `workload_identity_provider` from the new address; new `check_workload_identity_provider` (§4.4) |
| `.github/workflows/prepare-play-hsm.yml` | the job `sign`: `environment: play-signing`; the comments that name the environment (M14) |
| `.github/workflows/tests.yml`, `.github/workflows/tests/changes.sh` | the job and block `check-play-signing` (§10.3) |
| `TECHNICAL.md`, `FORKING.md`, `TESTS.md` | §8 |
| `.kiro/specs/check-play-signing/` | this spec |

Unchanged: `versions.tf`, `providers.tf`, `backend.tf`, `imports.tf`, `terraform.tfvars.example`,
`.terraform.lock.hcl`, the folder of `prepare-play-hsm.yml` and every other line of the workflow, `.github/actions/`,
`README.md`, every other spec.

## 3. Trust path of the check (M1, M3, M7)

1. The job `check` has `id-token: write` and asks GitHub for an OIDC token with the audience of the check provider.
   The token's `job_workflow_ref` is `‹owner›/‹name›/.github/workflows/check-play-signing.yml@‹ref›`.
2. Google's STS accepts it only when the check provider's condition holds:
   ```
   assertion.repository_id == "‹github_repository_id›"
   && assertion.job_workflow_ref == "‹github_repository›/.github/workflows/check-play-signing.yml@refs/heads/main"
   ```
   So only this workflow file, from `main`, of this repository gets a token. A run on another branch is refused.
   The workflow has no `workflow_call` trigger, so no other workflow can run it as a reusable workflow under its
   `job_workflow_ref`.
3. The federated principal is
   `principalSet://iam.googleapis.com/projects/‹number›/locations/global/workloadIdentityPools/github-check/attribute.repository_id/‹id›`.
   It has the role `playSigningChecker` on the project and nothing else.
4. The signing role is bound on the key ring to
   `principalSet://…/workloadIdentityPools/play-signing/attribute.repository_id/‹id›`. A principal set names its
   pool, so the check's tokens never match it.
5. Changing what the check may do needs a change of the configuration and an `apply` by the project's owner; a
   change of `check-play-signing.yml` reaches Google only after its merge into `main`, which the rulesets protect.

The project's owner keeps the rights of cloud-hsm-signing §3; the check reports what he changes outside the
configuration.

## 4. The configuration (M7, M8, M14, T2–T4)

### 4.1 Variables (`variables.tf`)

| Variable | Default | Validation |
|---|---|---|
| `pool_id` | `play-signing` (was `github`) | as before, `^[a-z0-9-]{4,32}$` |
| `provider_id` | `github-actions` | as before |
| `check_pool_id` (new) | `github-check` | `^[a-z0-9-]{4,32}$`, message as `pool_id`'s |
| `check_provider_id` (new) | `github-actions` | `^[a-z0-9-]{4,32}$`, message as `provider_id`'s |

The descriptions say which pool each names (the signing pool of `prepare-play-hsm`'s job `sign`; the pool of the
check workflow). That `check_pool_id` differs from `pool_id` is a `precondition` on the check pool (§4.2), not a
cross-variable validation, so both tools accept it. Nothing in the configuration names the id `github`; the
comment on `pool_id` says that a pool's id stays reserved for 30 days after its deletion.

### 4.2 Resources (`main.tf`)

Unchanged: the APIs, the data source, the state bucket, the key ring, the key, `google_project_iam_custom_role.signer`
and the audit configuration.

Changed or new (addresses are part of the design, because the changeover of §9 depends on them):

| Address | Content |
|---|---|
| `google_iam_workload_identity_pool.signing` | was `….github`; `workload_identity_pool_id = var.pool_id`; `depends_on` the APIs |
| `google_iam_workload_identity_pool_provider.signing` | was `….github`; in the signing pool; id `var.provider_id`; attribute mapping and `oidc` exactly as before; the condition as before with `assertion.environment == "play-signing"` instead of `"google-play"` (M14) |
| `google_kms_key_ring_iam_member.signing` | was `….signer`; role `google_project_iam_custom_role.signer.id`; member the `principalSet` of the signing pool and the repository id, as before |
| `google_iam_workload_identity_pool.check` (new) | `workload_identity_pool_id = var.check_pool_id`; `depends_on` the APIs; `lifecycle { precondition { condition = var.check_pool_id != var.pool_id, error_message = "check_pool_id must differ from pool_id." } }` |
| `google_iam_workload_identity_pool_provider.check` (new) | in the check pool; id `var.check_provider_id`; mapping `google.subject = assertion.sub`, `attribute.repository_id = assertion.repository_id`, `attribute.job_workflow_ref = assertion.job_workflow_ref`; condition of §3 item 2 built with `format()` from `var.github_repository_id` and `var.github_repository`; `oidc { issuer_uri = "https://token.actions.githubusercontent.com" }` |
| `google_project_iam_custom_role.checker` (new) | `role_id = "playSigningChecker"`, title `Play signing checker`, the permissions of §4.3; `depends_on` the APIs |
| `google_project_iam_member.checker` (new) | `project = var.project_id`, role `google_project_iam_custom_role.checker.id`, member `principalSet://iam.googleapis.com/${google_iam_workload_identity_pool.check.name}/attribute.repository_id/${var.github_repository_id}` |

The new addresses are what lets the changeover create the signing pool's resources next to the old ones: the
pool's id and an IAM member's member force a replacement, so keeping the old addresses would destroy the old pool
and its binding in the same `apply` that creates the new ones. No `moved` block: a move would plan the same
replacement. No `removed` block: the full `apply` of §9 destroys the old resources, which are in the state and no
longer in the configuration. Neither pools nor providers carry `prevent_destroy` (only the key and the bucket do),
so nothing stops their destruction.

The file's first comment names the environment `play-signing`. Comments: the file header says that the configuration has two pools, the signing pool, whose principal alone has
the signing role on the key ring, and the check pool, whose principal alone has the read-only role on the project;
no service account. The comment on the signing provider stays. The comment on the check role says that it holds
only read permissions, and that a permission is added only when the plan or an assertion needs it (check-play-signing
M3).

### 4.3 The role `playSigningChecker`

| Permission | Needed by |
|---|---|
| `resourcemanager.projects.get` | plan: `data.google_project.this`; assertion: the project number |
| `resourcemanager.projects.getIamPolicy` | plan: the audit configuration and `google_project_iam_member.checker`; assertion §6.4 |
| `serviceusage.services.get`, `serviceusage.services.list` | plan: `google_project_service.api` |
| `storage.buckets.get` | plan: `google_storage_bucket.state`; the bucket's location (§5.2) |
| `storage.objects.get`, `storage.objects.list` | `tofu init` and `plan`: reading the state object, listing the workspaces |
| `cloudkms.keyRings.get` | plan: the key ring |
| `cloudkms.keyRings.getIamPolicy` | plan: `google_kms_key_ring_iam_member.signing`; assertion §6.2 |
| `cloudkms.cryptoKeys.get` | plan: the key; assertion §6.1 |
| `cloudkms.cryptoKeys.list` | assertion §6.7 |
| `cloudkms.cryptoKeys.getIamPolicy` | assertion §6.3 |
| `cloudkms.cryptoKeyVersions.list` | assertion §6.1 |
| `iam.roles.get` | plan: the two custom roles |
| `iam.workloadIdentityPools.get` | plan: the two pools; assertion §6.6 |
| `iam.workloadIdentityPools.getAttestationRules` | plan: the two pools (the Google provider `hashicorp/google` reads a pool's attestation rules too, §13 item 7) |
| `iam.workloadIdentityPoolProviders.get` | plan: the two providers |
| `iam.workloadIdentityPoolProviders.list` | assertion §6.6 |
| `iam.serviceAccounts.list` | assertion §6.5 |

These are 19 permissions, in this order in `main.tf`, all supported in custom roles (§13 item 2). The rule for the
role is this list (T3): every permission is a read permission named in it, none is
`cloudkms.cryptoKeyVersions.useToSign` or a write permission (M3), and a permission joins the list only with the row
of the plan or the assertion that needs it. A read permission is one that Google's REST reference requires only
for methods that return data (`get`, `list`, `getIamPolicy` and other `get*` or `list*` methods) and that allows
neither `cloudkms.cryptoKeyVersions.useToSign` nor any change. `testIamPermissions` needs no permission. The role is bound on the project because the project's policy,
its services, its service accounts and the pools exist only at the project level; one binding is simpler to check
than several bindings on single resources. The bucket gets no binding of its own. Bound on the project,
`storage.objects.get` lets the check read every object of the project's buckets, and the only bucket is the state
bucket, which holds no secret.

### 4.4 Outputs (`outputs.tf`)

`workload_identity_provider` takes the name of `google_iam_workload_identity_pool_provider.signing`. New:
`check_workload_identity_provider`, the check provider's full name, for `PLAY_SIGNING_CHECK_PROVIDER`. The file's
first comment names both repository variables families.

## 5. The workflow (M1, M6, M7, M10, T1, T5, T8)

### 5.1 `check-play-signing.yml`

```yaml
name: check-play-signing
on:
  workflow_dispatch:
permissions: {}
jobs:
  check:
    runs-on: ubuntu-latest
    timeout-minutes: 20
    permissions:
      contents: read      # the checkout of the configuration
      id-token: write     # the OIDC token for the check pool (check-play-signing M7)
    steps: …
```

Steps, in order:

1. `actions/checkout@3d3c42e5aac5ba805825da76410c181273ba90b1 # v7` with `persist-credentials: false`.
2. **Check the settings** (`id: settings`): `python3 .github/workflows/check-play-signing/check.py settings`, with
   `env:` `HSM_PROVIDER: ${{ vars.PLAY_UPLOAD_HSM_PROVIDER }}`, `CHECK_PROVIDER: ${{ vars.PLAY_SIGNING_CHECK_PROVIDER }}`,
   `KEY_RING: ${{ vars.PLAY_UPLOAD_HSM_KEY_RING }}`, `KEY: ${{ vars.PLAY_UPLOAD_HSM_KEY }}`,
   `STATE_BUCKET: ${{ vars.PLAY_SIGNING_STATE_BUCKET }}`. `GITHUB_REPOSITORY`, `GITHUB_REPOSITORY_ID` and
   `GITHUB_REF` come from the runner.
3. `opentofu/setup-opentofu@a1320f892987e89d278cc92dc5adc984fb93aca4 # v2.0.2` with `tofu_version: 1.13.13`,
   `tofu_wrapper: false`.
4. **Get the federated Google credentials** (`id: auth`):
   `if: ${{ !cancelled() && steps.settings.outcome == 'success' }}`;
   `google-github-actions/auth@9f7340860df7cdfaba9f643d21e26ff0024a5e77 # v3.1.0` with
   `workload_identity_provider: ${{ vars.PLAY_SIGNING_CHECK_PROVIDER }}`, `create_credentials_file: true`,
   `export_environment_variables: true` (the provider and the backend read `GOOGLE_APPLICATION_CREDENTIALS`; its
   post step removes the file).
5. **Check the Google Cloud setup**: `if: ${{ !cancelled() && steps.settings.outcome == 'success' }}`;
   `python3 .github/workflows/check-play-signing/check.py check`, with the `env:` of step 2 plus
   `AUTH_TOKEN: ${{ steps.auth.outputs.auth_token }}` and `AUTH_OUTCOME: ${{ steps.auth.outcome }}`. It runs after
   a failed or skipped `auth` only to write the reason into the summary (§7).

No cache, no artifact, no upload: the plan file stays in `$RUNNER_TEMP`.

### 5.2 `check.py settings` and the derived values

`settings` validates and fails before any credential is requested. `check` runs the same validation again, so
neither step trusts the other's output; `settings` writes nothing but the summary and annotations.

| Input | Rule | Derived |
|---|---|---|
| `GITHUB_REF` | equals `refs/heads/main` | — |
| `GITHUB_REPOSITORY` | `^[A-Za-z0-9-]+/[A-Za-z0-9._-]+$` | `github_repository` |
| `GITHUB_REPOSITORY_ID` | `^[0-9]+$` | `github_repository_id` |
| `HSM_PROVIDER` | required; `^projects/([0-9]{1,20})/locations/global/workloadIdentityPools/([a-z0-9-]{4,32})/providers/([a-z0-9-]{4,32})$` | project number, `pool_id`, `provider_id` |
| `CHECK_PROVIDER` | required; the same pattern; same project number as `HSM_PROVIDER`; another pool | `check_pool_id`, `check_provider_id` |
| `KEY_RING` | required; `^projects/([a-z][a-z0-9-]{4,28}[a-z0-9])/locations/([a-z0-9-]+)/keyRings/([A-Za-z0-9_-]{1,63})$` | `project_id`, `location`, `key_ring` |
| `KEY` | required; `^[A-Za-z0-9_-]{1,63}$` | `key` |
| `STATE_BUCKET` | required; `^[a-z0-9][a-z0-9_-]{1,61}[a-z0-9]$` | `state_bucket` |

A failed rule fails the step: one line per input in the summary (§7.2) and one `::error::`. An empty variable is
"not set". `check` passes the derived values to `tofu` as `TF_VAR_‹name›` in the subprocess's environment only.
`state_bucket_location` is the `location` that `GET storage/v1/b/‹bucket›` returns; it is fixed at the bucket's
creation, so reading it hides nothing that `plan` could show.

Because every input of the configuration is derived from the variables the signing job uses, a variable that
names something else than the configuration's resources (for example `PLAY_UPLOAD_HSM_PROVIDER` still naming the
old pool) shows as a pending change.

### 5.3 `check.py check`: the plan

In `infra/play-signing/`, with `TF_IN_AUTOMATION=1` and `TF_INPUT=0`:

1. `tofu init -input=false -lockfile=readonly -backend-config=bucket=‹state_bucket›` (timeout 300 s).
2. `tofu plan -input=false -lock=false -detailed-exitcode -no-color -out=$RUNNER_TEMP/check-play-signing.tfplan`
   (timeout 600 s). Its standard output goes to `$RUNNER_TEMP/check-play-signing.plan.txt` only, not to the log,
   because the diff of a pending change can hold a person's address (for example in `exempted_members`); the log
   gets the list of item 3.
3. Exit code 0: passed. Exit code 2: `tofu show -json` of the plan file; the reason lists each entry of
   `resource_changes` whose `actions` is not `["no-op"]` or `["read"]`, as `‹address›: ‹actions›`, and each
   `output_changes` entry that is not a no-op, at most 30 entries and then "and ‹n› more". Any other exit code, a
   failed `init` or a timeout: failed, with the last 20 lines of the tool's standard error. The list goes to the
   log and the summary. The output of `show -json` is parsed only, never printed. When `show -json` fails or its
   output does not parse, the row fails with "changes are pending, but tofu show failed (exit ‹code›): ‹last
   lines›".

The plan does not run when the bucket's location could not be read; that is its reason. When `tofu` is not found
on `PATH` (the step *Set up OpenTofu* failed, and `auth` still ran), the plan row fails with `tofu was not found:
the step Set up OpenTofu failed`; the assertions still run.

`AUTH_OUTCOME` `failure` gives the message *`auth` failed* of §7.2. Any other value that is not `success` gives
"The step Get the federated Google credentials did not run (‹outcome›), so nothing was checked." In both cases
there is no HTTP call and no `tofu` call.

## 6. The assertions (M4, T6)

Each assertion is one function that returns a list of reasons (empty when it passed). Every one runs, whatever the
plan or another assertion returned. Each call uses the HTTP method of Google's REST reference: `GET`, without a
body, for every `get` and `list` call and for Cloud KMS `getIamPolicy` (`GET
/v1/{resource}:getIamPolicy?options.requestedPolicyVersion=3`); `POST` only for Resource Manager's `getIamPolicy`
(item 4) and for the three `testIamPermissions` calls (item 9), which are read-only. The bucket's location (§5.2)
and the project number (below) are `GET` calls too. Every call has
`Authorization: Bearer ‹AUTH_TOKEN›`, a timeout of 30 s and no retry; list calls follow
`nextPageToken` up to 20 pages, and a 21st page is a reason of that row, `more than 20 pages`. `‹kr›` is
`KEY_RING`, `‹k›` is `‹kr›/cryptoKeys/‹key›`, `‹p›` is
`projects/‹number›/locations/global/workloadIdentityPools`.

1. **The key.** `GET cloudkms/v1/‹k›`: `purpose` `ASYMMETRIC_SIGN`, `versionTemplate.protectionLevel` `HSM`,
   `versionTemplate.algorithm` `RSA_SIGN_PKCS1_4096_SHA256`, `importOnly` absent or false.
   `GET cloudkms/v1/‹k›/cryptoKeyVersions?view=FULL`: exactly one version in state `ENABLED`, with
   `protectionLevel` `HSM`, the algorithm above, no `importJob` and an `attestation`; every other version is in
   state `DISABLED`, `DESTROY_SCHEDULED` or `DESTROYED`, and each of them also has `protectionLevel` `HSM` and no
   `importJob`.
2. **The key ring's policy.** `GET cloudkms/v1/‹kr›:getIamPolicy?options.requestedPolicyVersion=3`: exactly one
   binding, role `projects/‹project_id›/roles/playUploadSigner`, members exactly
   `principalSet://iam.googleapis.com/‹p›/‹pool_id›/attribute.repository_id/‹id›`, no `condition`.
3. **The key's policy.** `GET cloudkms/v1/‹k›:getIamPolicy?options.requestedPolicyVersion=3`: no `bindings`.
4. **The project's policy.** `POST cloudresourcemanager/v1/projects/‹project_id›:getIamPolicy` with
   `{"options":{"requestedPolicyVersion":3}}`. No binding has a `condition`. Every member of every binding is one of:
   - in the binding of `roles/owner`, a `user:` member, and there is exactly one such member;
   - one of the two Google service agents that hold a role on a project with the six APIs of `local.services` (§13
     item 6), each in the binding of exactly its role: `serviceAccount:service-‹number›@gcp-sa-cloudkms.iam.gserviceaccount.com`
     in `roles/cloudkms.serviceAgent`, and `serviceAccount:‹number›@cloudservices.gserviceaccount.com` in
     `roles/editor`; either may be absent;
   - the check's principal set (§3 item 3), only in the binding of `projects/‹project_id›/roles/playSigningChecker`,
     which has no other member.
   Anything else, including any other `service-‹number›@…` address and a service agent in another role, is a
   reason. The reason names the role and the member's type only: the prefix before the first `:` (`user`, `group`,
   `domain`, `principal`, `principalSet`, …), for `deleted:` the first two prefixes (`deleted:user`), and
   `allUsers` or `allAuthenticatedUsers` as they are. It prints the member itself only for `serviceAccount:`
   members (M5). `auditConfigs` holds an entry for `cloudkms.googleapis.com` whose `auditLogConfigs` holds exactly
   the two entries `DATA_READ` and `DATA_WRITE`, each without `exemptedMembers`.
5. **No service account.** `GET iam/v1/projects/‹project_id›/serviceAccounts`: no `accounts`. The reason gives
   their number and e-mail addresses (a service account's address is not a person's).
6. **The pools and their providers.** For the signing pool and the check pool: `GET iam/v1/‹p›/‹pool›`: `state`
   `ACTIVE`, not `disabled`. `GET iam/v1/‹p›/‹pool›/providers` (deleted ones are not listed): exactly one provider,
   with the expected id, `state` `ACTIVE`, not `disabled`, `oidc` holds exactly `issuerUri`
   `https://token.actions.githubusercontent.com` (no `jwksJson`, no `allowedAudiences` or an empty list), `attributeMapping` exactly the expected map, and
   `attributeCondition` exactly the expected text. The expected texts and maps are the script's constants of §6.8,
   filled with the repository and its id.
7. **The keys of the key ring.** `GET cloudkms/v1/‹kr›/cryptoKeys`: exactly one key, `‹k›`.
8. **The expected conditions and mappings** are constants in `check.py`, written as the `format()` strings of
   `main.tf`. The test (§10.1) reads `main.tf` and fails when its strings or maps differ from the constants, so the
   configuration and the check cannot drift apart unnoticed. They are independent of `plan`: a condition changed in
   `main.tf` and applied passes the plan, but not this assertion until the constants change too.
9. **The check's own rights.** `testIamPermissions` on the key (`cloudkms.cryptoKeyVersions.useToSign`,
   `cloudkms.cryptoKeyVersions.create`, `cloudkms.cryptoKeyVersions.destroy`, `cloudkms.cryptoKeyVersions.update`,
   `cloudkms.cryptoKeyVersions.restore`, `cloudkms.cryptoKeys.update`, `cloudkms.cryptoKeys.setIamPolicy`), on the key ring (`cloudkms.keyRings.setIamPolicy`,
   `cloudkms.cryptoKeys.create`) and on the project through Resource Manager (`resourcemanager.projects.setIamPolicy`,
   `iam.workloadIdentityPoolProviders.update`, `iam.workloadIdentityPoolProviders.create`,
   `iam.workloadIdentityPoolProviders.delete`, `iam.workloadIdentityPoolProviders.undelete`,
   `iam.workloadIdentityPools.update`, `iam.workloadIdentityPools.delete`, `iam.workloadIdentityPools.undelete`,
   `iam.serviceAccounts.create`, `iam.serviceAccountKeys.create`, `iam.roles.create`, `iam.roles.update`,
   `iam.roles.delete`, `storage.buckets.update`, `storage.buckets.setIamPolicy`, `storage.objects.create`,
   `storage.objects.delete`, `serviceusage.services.disable`): each answer lists none of them. This shows M3 for
   these permissions against the real project; check 470 shows the whole role.

The project number in `HSM_PROVIDER` must equal the `projectNumber` of `GET cloudresourcemanager/v1/projects/‹project_id›`;
otherwise that is a reason of the row *The settings* (§7.1), and assertions 2 and 6 are still made with the number
of the variable.

## 7. Summary and messages (M5, M10, T7)

### 7.1 The job summary of `check`

```
## Google Cloud setup of the Play upload signing: passed            (or: failed, ‹n› of 11 checks)

Project `‹project_id›` (number ‹number›), key ring `‹kr›`, commit `‹sha›`.

| Check | Result | Details |
|---|---|---|
| The settings | ✅ | the variables name the project's resources |
| No changes pending (`tofu plan`) | ✅ | no changes |
| The HSM key | ✅ | `‹key›`: HSM, RSA_SIGN_PKCS1_4096_SHA256, one enabled version, generated in the HSM |
| The keys of the key ring | ✅ | only `‹key›` |
| The key ring's policy | ✅ | only `playUploadSigner` for the signing pool |
| The key's policy | ✅ | no binding |
| The project's policy | ✅ | one owner (a user account), ‹n› service agents, `playSigningChecker` for the check pool; KMS audit logs DATA_READ, DATA_WRITE |
| No service account | ✅ | none |
| The signing pool `play-signing` | ✅ | one provider `github-actions` with the expected condition and mapping |
| The check pool `github-check` | ✅ | one provider `github-actions` with the expected condition and mapping |
| The check's own rights | ✅ | no right to sign or change |
```

A failed row has ❌ and its reasons in *Details*, separated by `<br>`. The pending changes of the plan follow the
table as a list when there are any. Every value from Google or a variable in the summary has `|`, `` ` ``, `<`,
`>` and line breaks escaped or replaced, and is cut to 300 characters. The run then ends with one
`::error::The Google Cloud setup of the Play upload signing differs from the configuration: ‹n› checks failed. See the job summary.`
and exit 1. When everything passed, exit 0 and no annotation.

### 7.2 Messages

| Case | Summary and `::error::` |
|---|---|
| a variable not set | "The repository variable ‹NAME› is not set. The check is optional; to use it, set it as TECHNICAL.md, Checking the Google Cloud setup, says." |
| a variable malformed | "The repository variable ‹NAME› is not ‹what›: ‹value›. Set it to the output ‹output› of the configuration." |
| not on `main` | "Start check-play-signing on main: Google accepts the check's token only from main, and this run is on ‹ref›." |
| `CHECK_PROVIDER` in the signing pool, or another project number | "PLAY_SIGNING_CHECK_PROVIDER must name the check pool's provider (output check_workload_identity_provider), in the project of PLAY_UPLOAD_HSM_PROVIDER." |
| `auth` failed | "Google refused the check's token, so nothing was checked. The check provider's condition admits only check-play-signing.yml on main of this repository; check PLAY_SIGNING_CHECK_PROVIDER and that the last apply of the configuration passed. The step Get the federated Google credentials shows Google's answer." |
| `auth` did not run (`AUTH_OUTCOME` neither `success` nor `failure`) | "The step Get the federated Google credentials did not run (‹outcome›), so nothing was checked." |
| an HTTP call failed | the row's reason "‹method› ‹URL› failed with HTTP ‹status›: ‹Google's message›" (or the network error) |
| plan: changes | the row's reason "‹n› changes pending: run tofu plan with the configuration to see them, and apply from the change's branch", and the list |
| plan: error | "tofu ‹init|plan› failed (exit ‹code›): ‹last lines›" |
| plan: changes, `show -json` failed | the row's reason "changes are pending, but tofu show failed (exit ‹code›): ‹last lines›" |
| unexpected exception | "::error::check-play-signing failed: ‹message›", the stack on standard error, exit 1 |

The token never reaches the log, the summary or a subprocess's command line; `auth` registers it as a secret, so
GitHub masks it too.

## 8. Documentation (M11, M12, M14, T10)

All texts describe the current state only (cloud-hsm-cleanup M9).

**The environment (M14):** every mention of the environment `google-play` in `TECHNICAL.md` and `FORKING.md`
names `play-signing` instead: in `TECHNICAL.md` the workflow overview, the description of `sign`, the team as the environment's required
reviewer, step 1 of the one-time setup (*Create the environment `play-signing`*, with the same rules),
*Review deployments, tick `play-signing`*, and the bullet on who can sign with the condition's claims; in
`FORKING.md` the Google Play paragraph. Anchors such as `#release-procedure-google-play` name a section, not the
environment, and stay.

**`TECHNICAL.md`, *Signing with the Cloud HSM key*:**
- The bullet on who can sign keeps its text; a new bullet: "**The check can only read.** The workflow
  `check-play-signing` gets its credentials through a pool of its own, `github-check`, whose provider admits only
  `check-play-signing.yml` on `main` of this repository; its role `playSigningChecker` holds only read permissions,
  on the project. The signing role is bound to the pool `play-signing`, so the check's credentials cannot sign.
  The job `sign` is the only job of `prepare-play-hsm` with `id-token: write`; the job `check` of
  `check-play-signing` has it too, for its own pool."
- *One-time setup*: the configuration creates "two Workload Identity pools: `play-signing` with the GitHub provider
  of `sign` and the condition above, and `github-check` with the provider of the check (§ Checking the Google Cloud
  setup)", "the custom roles `playUploadSigner`, bound on the key ring to the signing pool's identity, and
  `playSigningChecker`, bound on the project to the check pool's identity". Step 3's defaults: `pool_id`
  (`play-signing`), `provider_id` (`github-actions`), `check_pool_id` (`github-check`), `check_provider_id`
  (`github-actions`). Step 5 is unchanged. A new optional step 8: set `PLAY_SIGNING_CHECK_PROVIDER` and
  `PLAY_SIGNING_STATE_BUCKET` from the outputs `check_workload_identity_provider` and `state_bucket`, then start the
  check on `main`.
- A sentence after the table of the tool commands: "A change of the configuration is applied from its branch
  before the merge: pull the branch, `init`, `apply`; then merge it and start `check-play-signing` on `main`."
- A new subsection **#### Checking the Google Cloud setup**, after *One-time setup*: what the check does (§1), how
  to start it (*Actions › check-play-signing › Run workflow*, branch `main`), the two repository variables, the
  table of §7.1's rows with one line each on what the row checks, what `plan` cannot see and is therefore asserted,
  its permissions (the list of §4.3), that it is optional and changes nothing, that its log shows the project's
  ids, the list of pending changes (addresses and actions, not the plan's diff) and the policies' roles but no
  person's address, and its failures (§7.2) with the fix of each.
  The sentence on the role reads: "The federated identity has the custom role `playSigningChecker` on the project
  and nothing else: 19 read permissions (‹the list of §4.3, in its order›)." It names no pattern of endings.
  Running it while an `apply` runs can show changes that the `apply` is making; start it again afterwards.

**`FORKING.md`, the Google Play paragraph:** one sentence: "Optionally, set `PLAY_SIGNING_CHECK_PROVIDER` and
`PLAY_SIGNING_STATE_BUCKET` and start `check-play-signing` on `main` to check your Google Cloud setup (see
[Checking the Google Cloud setup](TECHNICAL.md#checking-the-google-cloud-setup)); a fork that never starts it needs
neither."

**`TECHNICAL.md`, *Specs*:** `| — | A check of the Google Cloud setup of the Play upload signing | check-play-signing |`.

**`TESTS.md`:** checks 464–470 (§11) after 463. 464–466 are ✅, passed on 2026-12-27 by the maintainer (his
statement: §9 steps 1–7 done, the trial signing run (step 4) signed, the full `apply` (step 6) passed). 467 is ◩: *Partly verified:
the first run, on 2026-12-27 at 19:34 UTC on `main` at `af3d618`, passed the steps Check the settings, Set up
OpenTofu and Get the federated Google credentials (so the check pool, its condition and the role's binding work),
and failed 3 of the 11 checks: `tofu plan` with HTTP 403 because the role lacked
`iam.workloadIdentityPools.getAttestationRules`, and the key ring's and the key's policy with HTTP 404 because the
script sent `getIamPolicy` to Cloud KMS as `POST` instead of `GET`; the other eight checks passed. The run after
the fix is open.* 468–470 stay ⬜; in 470, "18 permissions" becomes "19 permissions". The Summary lists 464–466 among the checks that ran (on 2026-12-27, by the
maintainer, in Google Cloud and on GitHub), 467 among the partly verified ones (the run after the fix is open)
and 468–470 among those not run (by the maintainer, after 467). No run link, run id or run number.

`README.md` does not change.

## 9. The changeover (M8, M9, M12, M14, M15)

These are the maintainer's steps; the agent runs none of them. The pull request body lists them in this order. A run
of `sign` gets a token only when its environment and the provider in `PLAY_UPLOAD_HSM_PROVIDER` match: the old
provider admits `google-play`, the new one `play-signing`.

The first release with the HSM key (check 452) is made before the changeover, so it starts from a signing path that
Play has accepted.

1. **Before.** In his `terraform.tfvars`, no line sets `pool_id` or `provider_id` (a `pool_id = "github"` makes
   step 3 fail with "already exists"; remove the line).
2. **Create the environment `play-signing`** under *Settings › Environments › New environment*, with the rules of
   `google-play`: required reviewer the team `keltkey-maintainers`, *Prevent self-review* off, *Allow administrators
   to bypass configured protection rules* off, deployment branches `main` and `diagnostic/*` and no tag rule, no
   secret and no variable. It must exist before step 4: GitHub creates a missing environment that a job names
   without any protection rule. If `play-signing` already exists, open it and set exactly these rules. Check the
   environment part of 464 before step 3.
3. **Create, from the branch.** `git pull` the branch `check-play-signing`; in `infra/play-signing/`:
   `tofu init -backend-config=bucket=‹state_bucket›`, then
   ```sh
   tofu apply \
     -target=google_iam_workload_identity_pool_provider.signing \
     -target=google_kms_key_ring_iam_member.signing \
     -target=google_iam_workload_identity_pool_provider.check \
     -target=google_project_iam_member.checker
   ```
   The plan must show **7 to add, 0 to change, 0 to destroy** (the two pools, the two providers, the role
   `playSigningChecker` and the two bindings). If it shows anything to change or destroy, answer *no*, stop and
   report. The targets bring their dependencies; the old pool, its provider and its binding are not targeted and
   stay, so `sign` on `main` keeps signing through the old provider in `google-play`.
4. **Trial signing run** (check 465). Set `PLAY_UPLOAD_HSM_PROVIDER` to the new provider:
   `gh variable set PLAY_UPLOAD_HSM_PROVIDER --body
   "projects/‹number›/locations/global/workloadIdentityPools/play-signing/providers/github-actions"` (the old value
   with the pool `github` replaced by `play-signing`). Create a branch `diagnostic/‹topic›` from the pull request's
   branch, which already has `environment: play-signing`, and start `prepare-play-hsm` on it; approve `sign` in
   `play-signing`; it signs with the certificate SHA-256 of 446. Do not upload the bundle. IAM can take a few
   minutes to apply a new binding: if `sign` fails at *Get the federated Google credentials* or reaching the key,
   wait 10 minutes and run again. If it still fails, set `PLAY_UPLOAD_HSM_PROVIDER` back to the old value, which
   signs again on `main`, and report.
5. **Merge** the pull request right after the trial run passed. From setting the variable in step 4 until the merge,
   no release on `main` is possible: `main`'s `sign` still names `google-play`, which the new provider refuses. After
   the merge, `main`'s `sign` names `play-signing` and signs through the new provider. A branch `diagnostic/*`
   created before the merge still names `google-play` and fails the same way; create it again from `main`.
6. **Remove the old pool, from `main`.** Pull `main`; `tofu apply`: the plan must show **0 to add, 0 to change, 3
   to destroy**: `google_iam_workload_identity_pool.github`, `google_iam_workload_identity_pool_provider.github`
   and `google_kms_key_ring_iam_member.signer`. A second `tofu plan` shows no changes; `tofu output` shows the new
   provider's name in `workload_identity_provider`.
7. **Delete the environment `google-play`** under *Settings › Environments*; no workflow on `main` names it any
   more. Delete each `diagnostic/*` branch created before the merge, or create it again from `main` (step 5). A run
   on one of them would create `google-play` again without rules, and Google refuses its token since step 6.
8. **Start the check.** Set `PLAY_SIGNING_CHECK_PROVIDER` to the output `check_workload_identity_provider` and
   `PLAY_SIGNING_STATE_BUCKET` to the state bucket's name, then start `check-play-signing` on `main` (check 467).

Why this meets M9: at every step, only the signing providers have a principal set bound to the signing role: the
old provider (repository id, environment `google-play`, `prepare-play-hsm.yml` at `main` or `diagnostic/*`) until
step 6, and the new one with the same condition and the environment `play-signing` from step 3. Both environments
have the same protection rules, so either provider signs only after the maintainer's approval; the check
provider's principal set never has the signing role. A signing path works at every step: on `main` through the
old provider until step 4, on the trial branch through the new one in step 4, and on `main` through the new one
from step 5, before the old one goes in step 6. Releases on `main` pause only between the variable of step 4 and
the merge (M15); setting the variable back to the old provider ends the pause at any time before the merge
(step 4's fallback); after the merge it must stay. After step 6, Google keeps the old
pool deleted for 30 days, during which the owner could undelete it, and then removes it; its id `github` stays
reserved until then and the configuration never names it again. Its binding on the key ring is gone in step 6, so
an undeleted old pool could not sign.

Step 6 applies after the merge, from `main`, whose configuration is the branch's; every other `apply` of this change
runs from the branch before the merge (M12).

A fork with an existing setup follows the same steps with its own values; `TECHNICAL.md` does not describe them,
because they concern only setups created before this change.

## 10. Testing

### 10.1 `check-test.py` (`unittest`, standard library)

It loads `check.py` as a module (as `check-hold-test.py` does), replaces its HTTP function with a fake that answers
from a dict of `(method, URL)` to `(status, JSON)` and records every call, and puts a stub `tofu` (a small script
in a temporary directory, first on `PATH`) that prints given output and exits with a given code, and writes a given
plan JSON for `show -json`. Cases:

- *settings*: every variable missing, each malformed, the ref not `main`, the check provider in the signing pool or
  in another project, all valid (the derived `TF_VAR_*` values exactly as §5.2).
- *plan*: exit 0 passes; exit 2 lists the changes (with the cut after 30); exit 1, a failed `init` and a timeout
  fail with the last lines; `tofu` is called with `-lock=false`, `-lockfile=readonly`, `-detailed-exitcode`, never
  with `apply` or `import`; the token is not in any argument; exit 2 with a failing `show -json` and with output
  that does not parse (each fails with the reason of §5.3 item 3); the stub's `plan` output and its `show -json`
  plan both contain `user:someone@example.com`, and neither the script's standard output, nor its standard error,
  nor the summary contains it.
- *assertions*, each with a passing and every failing answer of §6: an imported key, a software key, two enabled
  versions, a disabled second version (passes), a destroy-scheduled and a destroyed second version (pass), a
  second version pending import or imported (fails); a second binding or member on the key ring, a condition; a
  binding on the key; a second owner, a group, a conditional binding, a user-created service account in a role, a
  `service-‹number›@other-project.iam.gserviceaccount.com` member in `roles/cloudkms.signerVerifier` (fails), the
  KMS service agent in `roles/editor` (fails), both service agents in their roles and neither of them (pass), the
  check principal in another role, the audit config missing a type, with an added `ADMIN_READ` or with exempted
  members; for a `user:`, `group:`, `deleted:user:` and `principal://…/subject/‹address›` member, the reason holds
  only the type, for a `serviceAccount:` member the address; a service account; a second provider, a disabled
  provider, another condition, another mapping, a provider with `oidc.jwksJson`, a provider with
  `allowedAudiences`, a deleted pool; a second key; a granted permission in
  `testIamPermissions`; HTTP 404 for the key's `getIamPolicy` and for `testIamPermissions` on the key (each fails
  its row); a 21st page of a list; an HTTP 403 and a network error in one assertion while the others still run.
- *methods*: the fake answers only the method §6 gives for each URL and answers HTTP 404 for any other method, as
  Google does; a passing run asserts the method of every recorded call: `GET` without a body for the two Cloud KMS
  `getIamPolicy` calls and for every `get` and `list` call, `POST` for Resource Manager's `getIamPolicy` and the
  three `testIamPermissions` calls. Rows *The key ring's policy* and *The key's policy* pass only with `GET`.
- *plan without `tofu`*: `tofu` not on `PATH` fails the plan row with its reason; the assertions still run.
- *summary*: all passed (no annotation, exit 0); some failed (rows, list, one annotation, exit 1); escaping of `|`,
  backticks, `<` and line breaks; no `user:` address in the output; the 300-character cut; `auth` failed and `auth`
  skipped (each only its reason, no HTTP call, no `tofu` call).
- *the configuration* (reads the repository's `infra/play-signing/main.tf`): the two condition `format()` strings
  and the two attribute mappings equal the constants of §6.8; the signing condition holds
  `assertion.environment == "play-signing"` and no `google-play`; the role `playSigningChecker` has exactly the
  permissions of §4.3, each once, compared as a set with a constant list in the test that is §4.3's table (no
  pattern of endings), none `useToSign` and none in the script's lists of §6.9; the role `playUploadSigner`
  is bound only by `google_kms_key_ring_iam_member.signing`; the check pool's principal set is bound only by
  `google_project_iam_member.checker`.

### 10.2 Static checks (acceptance criteria 3, 4, 7)

`grep` and a YAML parse (Python's `yaml` if installed, else the review) on `check-play-signing.yml` and `main.tf`
as the acceptance criteria say; `tofu fmt -check` and `tofu validate` with OpenTofu 1.13.13 downloaded outside the
repository and the provider from a filesystem mirror, as for cloud-hsm-signing (§13 below, *To verify by the implementation*).

### 10.3 `tests.yml` and `changes.sh`

A block `check_play_signing` in `changes.sh`, true when a path matches
`\.github/workflows/check-play-signing/|infra/play-signing/main\.tf$`, written as `check-play-signing=…`; the
header comment names it. A job `check-play-signing` in `tests.yml`: `needs: changes`, `if:` its output is `'true'`,
`ubuntu-latest`, `timeout-minutes: 5`, `contents: read`, the pinned checkout with `persist-credentials: false`, and
`python3 .github/workflows/check-play-signing/check-test.py`; its id joins the `needs` of `tests`, and
`check-play-signing: ${{ steps.changes.outputs.check-play-signing }}` in the `outputs:` of the job `changes`. The job
`play-signing-infra` already runs when `infra/play-signing/` changes.

### 10.4 What only Google Cloud and GitHub can show

The token exchange, the plan against the real state, the real answers of the APIs and the permissions' sufficiency:
checks 464–470.

## 11. Manual checks (T11)

464. ⬜ **The environment and the first apply** — §9 steps 1–3: *Settings › Environments* lists `play-signing`
     with the required reviewer `keltkey-maintainers`, administrators cannot bypass, the deployment branches `main`
     and `diagnostic/*` and no tag, no secret and no variable; the plan from the branch shows 7 to add, 0 to
     change, 0 to destroy; afterwards `gcloud iam workload-identity-pools list --location global` lists `github`,
     `play-signing` and `github-check`.
465. ⬜ **Signing through the new pool** — §9 step 4: `PLAY_UPLOAD_HSM_PROVIDER` names the provider in
     `play-signing`; a run of `prepare-play-hsm` on a branch `diagnostic/‹topic›` created from the pull request's
     branch waits for the approval in `play-signing` and signs, with the certificate SHA-256 of 446; the bundle is
     not uploaded. *(Optional:)* the audit log's `AsymmetricSign` entry of that run names a principal of the pool
     `play-signing`.
466. ⬜ **The old pool and environment removed** — §9 steps 6–7, after the merge: the plan from `main` shows 0 to
     add, 0 to change, 3 to destroy, exactly the old pool, its provider and its binding; a second plan shows no
     changes; `gcloud iam workload-identity-pools list --location global` lists `play-signing` and `github-check`,
     and with `--show-deleted` `github` as `DELETED`; `gcloud kms keyrings get-iam-policy` shows only
     `playUploadSigner` for the principal set of `play-signing`; *Settings › Environments* lists no `google-play`.
467. ⬜ **The check passes** — after the merge, *Actions › check-play-signing › Run workflow* on `main`: the run
     waits for no approval, `check` passes, and its summary shows the eleven rows of §7.1 as passed; the log shows
     no e-mail address of a person.
468. ⬜ **A deviation is reported** *(optional)* — save `PLAY_UPLOAD_HSM_KEY`, set it to `upload-x`, start the
     check on `main`: it fails; the row of the plan fails because the plan refuses to replace the protected key
     (`prevent_destroy`), the row *The HSM key* fails with HTTP 404 and the row *The keys of the key ring* names
     `upload` instead of `upload-x`; the rows *The key's policy* and *The check's own rights* fail with HTTP 404
     (or 403) for `upload-x`; the rows *The settings*, *The key ring's policy*, *The project's policy*, *No service
     account* and the two pool rows pass; one annotation. Restore the variable; a new run passes.
     While it is set, do not start `prepare-play-hsm`.
469. ⬜ **Only from main** — the check started on another branch fails at *Check the settings* with the message of
     §7.2, and requests no token.
470. ⬜ **The check cannot sign** — the row *The check's own rights* of 467 passed, and the owner's
     `gcloud projects get-iam-policy` shows `playSigningChecker` only for the principal set of `github-check`, and
     `gcloud iam roles describe playSigningChecker --project ‹project_id›` lists exactly the 19 permissions of
     §4.3.

## 12. Invariants, MUSTs and how each is checked

| Invariant | Owner | Why there | Static check (agent) | Real system (maintainer) |
|---|---|---|---|---|
| M3: the check cannot sign or change | the configuration: the role's permissions and its one binding; the workflow: no `apply` | Google enforces the role wherever the token is used; the workflow file alone cannot widen it | acceptance criteria 3 and 4; §10.1 *the configuration* | 467 (row *own rights*), 470 |
| M9: no window in which a second provider can sign (only the old and the new signing provider, never the check provider); a signing path works throughout | the order of §9 and the resource addresses of §4.2 | the addresses make a create-only first `apply` possible | §10.1 (the signing role bound only by the signing pool's binding); the addresses in `main.tf` | 464 (0 to destroy), 465 (signs), 466 (3 to destroy, exactly the old) |
| cloud-hsm-signing M3 (read as in §0, with M14): of all GitHub jobs only `sign` in `play-signing` can sign; the check's tokens cannot use the key | Google Cloud: the signing provider's condition (only the environment's name changed), the key ring's one binding and the check role's permissions | as before; the check principal's only right comes from its role | the signing provider's condition in `main.tf` is byte for byte the one on `main` with `google-play` replaced by `play-signing`; one binding of `playUploadSigner`; no `google_service_account`; the only other IAM resources are `google_project_iam_member.checker` with `playSigningChecker` and the audit configuration; the check principal's only role is `playSigningChecker`, and that role has exactly the read permissions listed in §4.3, none `useToSign` (§10.1 *the configuration*) | 466, 467, 470 |
| M13: the check can read the state object | the configuration: `storage.objects.get` and `storage.objects.list` in `playSigningChecker`, bound on the project | the state bucket has no binding of its own | acceptance criterion 3 (§4.3's list) | 467 (the plan row passes) |
| prepare-play M3 and play-release-build M6 (kept for `play-signing`, M14): deployment branches `main` and `diagnostic/*`, required reviewer `keltkey-maintainers`, only `sign` of `prepare-play-hsm.yml` names the environment | GitHub's environment `play-signing` (the maintainer) | GitHub enforces the environment's rules for every job that names it | acceptance criterion 7; no workflow except `prepare-play-hsm.yml`'s `sign` has `environment: play-signing` | 464 |
| cloud-hsm-signing M1: HSM key, not exportable | Cloud KMS, the configuration (unchanged) | as before | the key's resource unchanged | 467 (row *The HSM key*) |
| cloud-hsm-signing M29: the audit logs on | the configuration (unchanged) | as before | the audit configuration unchanged | 467 (row *The project's policy*) |
| cloud-hsm-signing M4: `sign` signs with the HSM key, no secret | `prepare-play-hsm.yml` (only the environment's name changed) | as before | acceptance criterion 7 | 465 |
| The check's expectations equal the configuration | `check-test.py` | the constants would otherwise drift | §10.1 *the configuration* | 467 |
| No person's address in the log | `check.py` | the logs are public | §10.1 *summary* and *plan* | 467 |

## 13. Facts (T12)

Verified on 2026-12-27; items 2, 7 and 8 on 2026-12-28:

1. **Direct federation** (Google's *Identity federation: products and limitations*): Cloud Key Management Service,
   Identity and Access Management and Resource Manager: GA, "Google Cloud API: No known limitations" (Resource
   Manager: only the Organizations API is unsupported, which the check does not call). Cloud Storage: GA, "supported
   only for uniform bucket-level access buckets", which the state bucket is. Service Usage belongs to *Service
   Infrastructure*, Preview, whose only listed API limitation concerns creating a managed service.
2. **Custom roles:** all 19 permissions of §4.3 are `SUPPORTED` in Google's *Custom roles permissions support*,
   `iam.workloadIdentityPools.getAttestationRules` among them.
3. **Protection:** in `main.tf` only the key and the state bucket have `prevent_destroy`; the pool and the provider
   have no `lifecycle` block.
4. **Deleted pools** (*Manage workload identity pools and providers*; REST `workloadIdentityPools.delete`): a
   deleted pool can be undeleted for 30 days, then the deletion is permanent; until then its name cannot be reused.
   "Credentials issued for a deleted pool do not grant access to resources. If the pool is undeleted, and the
   credentials are not expired, they grant access again." Providers behave alike. Deleted ones are listed only with
   `showDeleted`.
5. **Replacements:** `workload_identity_pool_id` of the pool and `member` of `google_kms_key_ring_iam_member` force
   a new resource in the provider `hashicorp/google`, hence the new addresses (§4.2). `-target` exists in both
   OpenTofu and Terraform and does not destroy resources that are not targeted.
6. **Service agents** (Google's *Service agents* reference, updated 2026-12-16): of the six APIs of
   `local.services`, only Cloud KMS has a service agent that is granted a role on the project,
   `service-PROJECT_NUMBER@gcp-sa-cloudkms.iam.gserviceaccount.com` with `roles/cloudkms.serviceAgent`. The Google
   APIs Service Agent `PROJECT_NUMBER@cloudservices.gserviceaccount.com` is granted `roles/editor` on the project.
   The other agents of these APIs (`…@gs-project-accounts.iam.gserviceaccount.com` of Cloud Storage,
   `…@gcp-ri-identitypool.iam.gserviceaccount.com` of IAM, and further ones of Cloud Storage and Cloud KMS) are
   granted no role on the project. A user-managed service account's address is
   `‹account-id›@‹its project›.iam.gserviceaccount.com`, so a pattern such as `service-‹number›@‹any›` can be
   matched by an account of another project; §6.4 therefore admits only the two exact addresses.
7. **What the provider reads** (`hashicorp/google` 8.12.0, the version of the lock file; its source
   `google/services/iambeta/resource_iam_workload_identity_pool.go` and `…_provider.go`): reading
   `google_iam_workload_identity_pool` sends `GET …/workloadIdentityPools/‹id›` and then `GET
   …/workloadIdentityPools/‹id›:listAttestationRules`, which Google refuses without
   `iam.workloadIdentityPools.getAttestationRules`; reading `google_iam_workload_identity_pool_provider` sends only
   `GET …/providers/‹id›` (`iam.workloadIdentityPoolProviders.get`). The IAM members read the policies with Cloud
   KMS `keyRings.getIamPolicy` (`google/services/kms/iam_kms_key_ring.go`) and Resource Manager
   `projects.getIamPolicy` (`google/services/resourcemanager/iam_project.go`), whose permissions §4.3 holds. No
   further permission is read for the resources of §4.2. The permission's name is the one Google's HTTP 403 named
   in the first run of check 467. In that run, the plan read every resource that does not depend on a pool
   (`data.google_project.this`, the services, the bucket, the key ring, the key, the custom roles, the audit
   configuration) without an error. The resources that depend on a pool are the providers and the two IAM members,
   and the source above covers them.
8. **HTTP methods** (Google's REST references): Cloud KMS `getIamPolicy` of a key ring and of a key is `GET
   https://cloudkms.googleapis.com/v1/{resource}:getIamPolicy` with `options.requestedPolicyVersion` as a query
   parameter, and a `POST` to it answers HTTP 404; Cloud KMS `testIamPermissions`, Resource Manager v1
   `projects.getIamPolicy` and `projects.testIamPermissions` are `POST`; every `get` and `list` method of §6 is `GET`.

To verify by the implementation: that `tofu validate` passes offline with the provider from a filesystem mirror and
the committed lock file, as for cloud-hsm-signing (its §14).

To verify by the maintainer at check 467: that the federated token works for each API of §6 and for the provider
and the backend in `plan`, and that the 19 permissions suffice. If the plan or an API refuses for a missing
permission or a missing quota project, or the row *The project's policy* names a Google service agent that §6.4
does not list, the check fails with Google's message or that reason; the fix is a follow-up change of the
role or the provider configuration, decided by the maintainer.
