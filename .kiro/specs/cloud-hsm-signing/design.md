# KeltKey — Design: cloud-hsm-signing, the upload key in Google Cloud HSM

Related: [requirements](requirements.md) ("R*n*") · [tasks](tasks.md) · [spec conventions](../../steering/keltkey-specs.md) · [workflow rules](../../steering/keltkey-workflows.md) · [docs rules](../../steering/keltkey-docs.md) · [prepare-play design](../prepare-play/design.md) · [play-release-build design](../play-release-build/design.md)

**Citation style.** This spec's maintainer decisions are **M1–M33**, its proposals (technical decisions the
maintainer has not confirmed, apart from those M33 confirms) **T1–T17**. Decisions of earlier specs are always qualified with their spec folder
name. In the workflow, the scripts, the configuration and the comments of this change, the first citation in a
comment is qualified (`cloud-hsm-signing M22`), and so is any citation of this spec that follows a citation of
another spec in the same comment.

## 0. Decision log (authority)

### Maintainer decisions

A MAY is a decision the maintainer stated or confirmed without a keyword; this design follows it, and it binds no
later change. A MUST or MUST NOT is checked strictly. The maintainer gave M1, M3, M4, M9 and M29 the strength MUST, and M11 and M32 MUST where they say
so. §16 names how each of these MUSTs is checked.

| # | Strength | Decision | Overrules |
|---|---|---|---|
| M1 | MUST | **The upload key becomes a key created in Google Cloud's HSM that cannot be exported, so it cannot be stolen, only misused.** | **play-release-build M15**, for the HSM workflow: no PKCS12 keystore and no secrets `PLAY_UPLOAD_*` |
| M2 | MAY | **Google Cloud is chosen so that no new authentication path needs hardening:** the maintainer's Google account that owns the Play developer account is already hardened (Advanced Protection, passkeys only). | — |
| M3 | MUST | **To prevent misuse, federated credentials from the existing GitHub environment `google-play` are added, so only that environment (still with the maintainer's approval) can use the key.** Google Cloud accepts a token only when the repository id, the environment `google-play`, the workflow file (claim `job_workflow_ref`) and the ref `main` or `diagnostic/*` all match; these are standard claims of GitHub's OIDC token, so no change of the token format is needed. The project's owner is the documented exception (M33, §3): the MUST applies to every GitHub job and to every principal the configuration binds. | — |
| M4 | MUST | **The workflow is adjusted to sign using the HSM key.** | **play-release-build M6**, for the HSM workflow, as far as the job `sign` references the environment's secrets |
| M5 | MAY | **Manual step by the maintainer: Google Play exchanges the upload key through an upload key reset, reason "migration to HSM".** | — |
| M6 | MAY | **Forks should also be able to use the HSM path;** a minimal infrastructure-as-code project goes into this repository. The HSM key costs about as much as the DNS domain, which a publishing fork needs anyway. | — |
| M7 | MAY | **A fork that does not publish, and only runs the app on the forker's own device, can use the dev build, if the forker consciously decides so.** Such a fork can use an unregistered DNS domain, and it does not need the HSM. `FORKING.md` says so at the top and in step 1, recommends a name that can never be registered (for example under `.internal`), and says that such a fork's proof-of-possession check fails and that the forker may merge anyway. | — |
| M8 | MAY | **The current signing path keeps working during the changeover: the current signing workflow is duplicated, the HSM adjustments are applied to the copy, and the old workflow continues to work unchanged.** | — |
| M9 | MUST | **`prepare-play.yml`, `.github/workflows/prepare-play/` and `.github/actions/sign-bundle/` MUST stay byte for byte unchanged.** | — |
| M10 | MAY | **The configuration is plain HCL that both OpenTofu and Terraform accept;** CI checks it with OpenTofu; `TECHNICAL.md` gives the commands for both tools and says that only OpenTofu is tested by CI. The design decides how the provider lock file is handled (T10). | — |
| M11 | MAY; MUST where stated | **The state is kept in a Cloud Storage bucket in the same project, not in a local file.** The design MUST solve the bootstrap (the bucket has to exist before the state can be kept there); the bucket MUST be private, with uniform bucket-level access and object versioning; the steps for a fork MUST be documented. | — |
| M12 | MAY | **The maintainer creates the Google Cloud project and links billing in the console;** the configuration creates everything inside the project, apart from the bootstrap of M32, whose results it then manages. | — |
| M13 | MAY | **The location is an input of the configuration with no default; upstream uses the multi-region `europe`.** | — |
| M14 | MAY | **The configuration lies in `infra/play-signing/`,** documented in `TECHNICAL.md`. | — |
| M15 | MAY | **The key's algorithm is `RSA_SIGN_PKCS1_4096_SHA256`;** a quantum-safe variant only if it is already usable today for this purpose; the design states what it verified about this (§14 item 7). The configuration protects the key against accidental deletion. | — |
| M16 | MAY | **The signing right is granted directly to the federated identity; no service account exists.** A service account would be used only if Google's PKCS #11 library does not work with such credentials, and then only after asking the maintainer. | — |
| M17 | MAY | **The configuration grants the signing right to the federated identity only and to no person;** `TECHNICAL.md` says so. | — |
| M18 | MAY | **Only the HSM workflow's job `sign` gets `id-token: write`;** every other job keeps its permissions. prepare-play M6 (MUST) applies to the HSM workflow as "no job has write access to the repository". | **play-release-build M20**, for the HSM workflow, as far as `sign` has `permissions: {}`; **prepare-play design §12.2**, for the HSM workflow, as far as no permission may be `write` |
| M19 | MAY | **`jarsigner` signs through Google's PKCS #11 library `libkmsp11`, which the job downloads on the runner;** no copy of the library is in the repository, which holds only the fixed release and its SHA-256, and the job checks the SHA-256. **The credentials of `sign` come either from `google-github-actions/auth`, pinned to a full commit SHA, or from the action's own code, as certificate mode does (T6); the spec fixes neither** (default and alternative: §4.2). | **play-release-build M16**, for the HSM workflow, as far as the job downloads and runs `libkmsp11` and, when `auth` is used, an action of another owner runs in `sign` |
| M20 | MAY | **The signing logic is a new action `.github/actions/sign-bundle-hsm/`.** | **play-release-build M16**, for the HSM workflow, as far as the action is `.github/actions/sign-bundle` |
| M21 | MAY | **The HSM workflow is `.github/workflows/prepare-play-hsm.yml`.** | — |
| M22 | MAY | **A run base for the HSM workflow:** a repository variable that the HSM workflow adds to its own run number wherever the old workflow uses the run number, for `versionCode` and n. The HSM workflow's job `version` fails when the old workflow's latest run number has reached the base. An unset base counts as 0. | **prepare-play M9 and M12**, for the HSM workflow, as far as they use the run number alone |
| M23 | MAY | **The HSM workflow has its own copy of `version.py` and its test,** with the run base and its own workflow name in the texts. | — |
| M24 | MAY | **A manual mode of the HSM workflow, in `google-play` with the maintainer's approval, creates the self-signed certificate with the HSM key once** and shows the PEM and its SHA-256 in the run's summary. | **prepare-play T5**, for the HSM workflow, as far as the run has no input |
| M25 | MAY | **The certificate is kept in a variable of the environment `google-play`, `PLAY_UPLOAD_HSM_CERTIFICATE`;** the other HSM settings use the family `PLAY_UPLOAD_HSM_*`. | — |
| M26 | MAY | **The certificate's subject is `CN=‹DEVELOPER_NAME› upload key (Cloud HSM)`, its validity 30 years.** | — |
| M27 | MAY | **The keystore path goes away with the old workflow, in the cleanup;** `FORKING.md` describes the HSM path only. | — |
| M28 | MAY | **Documentation during the changeover:** `TECHNICAL.md` *Release procedure (Google Play)* describes `prepare-play-hsm` as the path that replaces `prepare-play`, in a subsection *Signing with the Cloud HSM key* and a list *Changeover*; the existing `prepare-play` text stays and gets one sentence that it is replaced after the changeover. | — |
| M29 | MUST | **Cloud KMS data-access audit logs are on,** so each signature is recorded in Google Cloud. | — |
| M30 | MAY | **Checks:** a job of `tests.yml` runs `tofu fmt -check` and `tofu validate` when `infra/play-signing/` changes; the action's unit tests replace Google's library and the token exchange with fakes; the first real signature is a check for the maintainer. | — |
| M31 | MAY | **The order of the switch-over:** project and billing, then the configuration; the environment's variables; the certificate; one trial run on `diagnostic/‹topic›`, its bundle not uploaded; the upload key reset; releases with `prepare-play` until Play shows the new key as active, then with `prepare-play-hsm`; then the cleanup change. | — |
| M32 | MAY; MUST where stated | **The bootstrap of the state (M11) through imports:** the maintainer creates the empty state bucket by hand (one `gcloud` command, documented) and enables the APIs `serviceusage` and `cloudresourcemanager` by hand; `init` uses the bucket as backend from the start (no override file, no local state, no `-migrate-state`); the first `apply` imports the bucket and the two APIs through `import` blocks, so that mistakes in the manual setup are corrected through HCL. The project and its billing link are not imported (M12). The design notes what cannot be corrected through HCL and protects the bucket against destruction. **The `import` blocks MUST work in both OpenTofu and Terraform.** Check 443 covers the bootstrap. | — |
| M33 | MAY | **Confirmed proposals:** the owner can sign and `TECHNICAL.md` says so (R2.4, §3); certificate mode builds the certificate in the action's own code (T6); R4.4 is a MAY; the two APIs are enabled outside the configuration (and imported, M32); `libkmsp11` in the signing job, with the credentials of M19; OpenTofu's lock file (T10). | — |

### Proposals (technical decisions, not confirmed by the maintainer)

| # | Decision | Overrules | Where |
|---|---|---|---|
| T1 | **Jobs and modes:** the HSM workflow has the old workflow's four jobs and one boolean input `certificate` (default off). Off: `version`, `build`, `sign`, `release-link` as in the old workflow. On: only `sign` runs, in certificate mode. | **prepare-play T1**, for the HSM workflow, as far as every job always runs | §4 |
| T2 | **`version.py` of the HSM workflow** is the old script plus the run base `PLAY_UPLOAD_HSM_RUN_BASE` (repository variable; empty is 0, otherwise digits only), the check of the old workflow's latest run number and the name `prepare-play-hsm` in its texts. | — | §5 |
| T3 | **`check-bundle.sh` and its test are copied** to `.github/workflows/prepare-play-hsm/` (comments only differ), because a workflow's scripts lie in its own folder and the old folder must not change (M9). | — | §2 |
| T4 | **The action `sign-bundle-hsm`** has two modes, `bundle` and `certificate`. In `bundle` mode it downloads `libkmsp11`, checks its SHA-256, writes the library's configuration with the upload certificate, checks that the PKCS #11 key store holds exactly one key with exactly that certificate, signs with `jarsigner` and checks the result as `sign-bundle` does. | **play-release-build T10–T12**, for the HSM workflow (tool calls and keystore file) | §7 |
| T5 | **`libkmsp11` 1.9** (`libkmsp11-1.9-linux-amd64.tar.gz`, SHA-256 `5397f965073cd5d1e2c43e5148f102f31a7c835902f97eb41c7c9c0f1b876a40`) from Google's GitHub release `pkcs11-v1.9`. | — | §7.3 |
| T6 | **Certificate mode builds the certificate in the action's own code** (DER with Node.js built-ins), signs its to-be-signed part with Cloud KMS's REST method `asymmetricSign` using the federated access token of §4.2, and checks it with the key's public key. It refuses when the environment's certificate is already set and belongs to the key. | — | §7.5 |
| T7 | **The environment's variables:** `PLAY_UPLOAD_HSM_PROVIDER`, `PLAY_UPLOAD_HSM_KEY_RING`, `PLAY_UPLOAD_HSM_KEY`, `PLAY_UPLOAD_HSM_CERTIFICATE`. | — | §4.3 |
| T8 | **The configuration's resources:** the APIs, the state bucket, a key ring with one HSM key, a Workload Identity pool and GitHub provider with the attribute condition of M3, a custom role with exactly the four permissions the library and certificate mode need, bound on the key ring to the federated identity, and the KMS audit log configuration. | — | §6 |
| T9 | **The mechanism of M32:** `import` blocks in `imports.tf` with `id` from `var.project_id` and `var.state_bucket`; `serviceusage.googleapis.com` joins the managed APIs; the bucket has `prevent_destroy` and a postcondition on its project number; `gcloud storage buckets create` with uniform bucket-level access and public access prevention, versioning set by the first `apply`. | — | §6.2, §6.4 |
| T10 | **The lock file** `.terraform.lock.hcl` is OpenTofu's, committed, with hashes for `linux_amd64`, `darwin_amd64`, `darwin_arm64` and `windows_amd64`. Terraform's `init` changes it locally to its own entry; that change is not committed. | — | §6.5 |
| T11 | **Pins:** `google-github-actions/auth` v3.1.0 at `9f7340860df7cdfaba9f643d21e26ff0024a5e77` (when it is used, §4.2); `opentofu/setup-opentofu` v2.0.2 at `a1320f892987e89d278cc92dc5adc984fb93aca4` with OpenTofu 1.13.13; the provider `hashicorp/google` `~> 8.12`. | — | §4, §6, §8 |
| T12 | **Documentation** as §9. | **prepare-play M20**, as far as *The first upload* of a new app id uses `prepare-play` runs | §9 |
| T13 | **Tests** as §12, in the jobs `play-hsm-version`, `play-hsm-bundle-check`, `sign-bundle-hsm` and `play-signing-infra` of `tests.yml`. | — | §8, §12 |
| T14 | **Manual checks** are `TESTS.md` checks 442–452. | — | §13 |
| T15 | **Facts** as §14. | — | §14 |
| T16 | **Messages and summaries** as §5 items 2 and 3, §7.6 and §11. | — | §5, §7, §11 |
| T17 | **The copy keeps every `prepare-play` decision with its strength, unless this log overrules it.** | — | §4, §5 |

### Decisions of earlier specs this spec revises

All revisions apply to the HSM workflow only; the old workflow keeps every decision of `play-release-build` and
`prepare-play` (M9). Revised: play-release-build M6 (by M4), M15 (by M1), M16 (by M19, M20), M20 (by M18) and T10–T12
(by T4); prepare-play M9 and M12 (by M22), M20 (by T12), T1 (by T1), T5 (by M24) and the static check of its design §12.2
(by M18).

## 1. Overview

```
maintainer, once: Google Cloud project + billing (console) → tofu/terraform apply in infra/play-signing/
                  → environment variables PLAY_UPLOAD_HSM_* → certificate-mode run → PLAY_UPLOAD_HSM_CERTIFICATE
                  → trial run on diagnostic/‹topic› → Play Console: upload key reset, "migration to HSM"

maintainer, each release: Actions › prepare-play-hsm › Run workflow, on main or diagnostic/‹topic›
  │
version       version.py (copy): run base + run number → versionCode, n; old workflow's latest run < base?
  ▼           tag free? → outputs, summary
build         as the old workflow: Gradle bundleRelease unsigned, check-bundle.sh (copy), play-bundle-unsigned
  ▼  environment google-play: the maintainer approves
sign          id-token: write; google-github-actions/auth (default) or own code → GitHub OIDC token → Workload Identity Federation
              (repository id, environment, workflow file, ref) → short-lived credentials file
              $/.github/actions/sign-bundle-hsm: libkmsp11 (pinned SHA-256) + SunPKCS11 + jarsigner
              → Cloud KMS asymmetricSign in the HSM → artifact keltkey-play-‹versionName›
  ▼
release-link  as the old workflow, naming prepare-play-hsm
```

The HSM workflow builds exactly as the old one. Its job `sign` has no secret. It asks GitHub for an OIDC token,
exchanges it at Google's Security Token Service for a federated access token, and runs `jarsigner` with the JDK's
SunPKCS11 provider over Google's library `libkmsp11`, which sends the one signature of the bundle to Cloud KMS. The
key never leaves the HSM; the token only lets this job, in this environment, from this workflow file, on `main` or
`diagnostic/*`, sign with it.

**Technology stack (locked).** GitHub Actions YAML; Python 3.8+ standard library for `version.py`; Bash for the
bundle check and inline steps; a JavaScript action on Node.js 24 built-ins (`node:fs`, `node:path`,
`node:child_process`, `node:crypto`, `node:util`, `node:url`, global `fetch`) running `jarsigner`, `keytool` and
`tar` of the runner image; Google's `libkmsp11` 1.9 (downloaded, T5); `google-github-actions/auth` (T11) by default
or the action's own token exchange instead (M19, §4.2); HCL for
OpenTofu 1.13 and Terraform 1.10 or later with the provider `hashicorp/google` 8.x; `opentofu/setup-opentofu` in
`tests.yml`. Google Cloud: Cloud KMS (HSM), IAM Workload Identity Federation, STS, Cloud Storage, Cloud Audit Logs.
No change to Gradle, `buildSrc`, the app or any dependency of the build.

## 2. Files

| File | Change |
|---|---|
| `.github/workflows/prepare-play-hsm.yml` | new (§4) |
| `.github/workflows/prepare-play-hsm/version.py`, `version-test.py` | new: copies of the old files, changed per §5 and §12.1 (mode `755`) |
| `.github/workflows/prepare-play-hsm/check-bundle.sh`, `check-bundle-test.sh` | new: copies, comments and usage line only (T3; mode `755`) |
| `.github/actions/sign-bundle-hsm/action.yml`, `sign-bundle-hsm.mjs`, `post.mjs`, `sign-bundle-hsm.test.mjs` | new (§7, §12.3) |
| `infra/play-signing/versions.tf`, `providers.tf`, `backend.tf`, `imports.tf`, `variables.tf`, `main.tf`, `outputs.tf`, `terraform.tfvars.example`, `.terraform.lock.hcl` | new (§6) |
| `.github/workflows/tests.yml`, `.github/workflows/tests/changes.sh` | four new jobs and blocks (§8) |
| `.gitignore` | the configuration's local files (§6.6) |
| `TECHNICAL.md`, `FORKING.md`, `TESTS.md` | §9 |
| `.kiro/specs/cloud-hsm-signing/` | this spec |

Unchanged (M9): `prepare-play.yml`, `.github/workflows/prepare-play/`, `.github/actions/sign-bundle/`. Unchanged:
`README.md`, `.env.example`, every other spec.

## 3. Google Cloud and GitHub, the trust path (M1–M3, M16–M18)

1. The job `sign` of `prepare-play-hsm.yml` runs only in the environment, so only on `main` or `diagnostic/*`
   (prepare-play M3) and only after the maintainer's approval.
2. It has `id-token: write` and requests a GitHub OIDC token with the audience of the Workload Identity provider.
   The token carries `repository_id`, `environment`, `job_workflow_ref` and `ref`.
3. Google's STS accepts the token only when the provider's attribute condition holds (§6.2). The federated principal
   is `principalSet://iam.googleapis.com/projects/‹number›/locations/global/workloadIdentityPools/‹pool›/attribute.repository_id/‹id›`.
4. That principal has, on the key ring, a custom role with `cloudkms.cryptoKeys.list`,
   `cloudkms.cryptoKeyVersions.list`, `cloudkms.cryptoKeyVersions.viewPublicKey` and
   `cloudkms.cryptoKeyVersions.useToSign`, the minimum the library needs (its user guide, *Authentication and
   Authorization*). The key ring holds only the HSM key. No person and no service account has the role.
5. The old workflow's `sign` runs in the same environment but has `permissions: {}`, so it cannot request a token,
   and the condition on `job_workflow_ref` refuses its token even if a later change gave it one.

Owner. The configuration grants the signing right to no person, but the project's owner can still sign: the basic
role *Owner* includes `cloudkms.cryptoKeyVersions.useToSign` and `viewPublicKey` on every key of the project, and
`cloudkms.keyRings.setIamPolicy`, so he can also grant the right to anyone (§14 item 11). The basic role *Editor*
does not include `useToSign`. Each signature by the owner is in the audit log like the workflow's (M29). The owner
can also change the audit configuration and the provider's condition; such a change is written to the Admin
Activity audit log, which is always on and cannot be turned off, and the next `plan` shows it as drift. The
restriction of this section therefore keeps the key from every GitHub job but the HSM workflow's `sign`, not from the
owner, whose account is the hardened one of M2. Check 445 confirms it against the real project.

## 4. The workflow `.github/workflows/prepare-play-hsm.yml` (M8, M18, M21, M24, T1, T7)

### 4.1 Trigger and jobs

```yaml
on:
  workflow_dispatch:
    inputs:
      certificate:
        description: Create the upload certificate of the HSM key instead of a bundle (once, see TECHNICAL.md)
        type: boolean
        default: false
permissions: {}
```

| Job | `if` | Permissions | As the old workflow, except |
|---|---|---|---|
| `version` | `${{ !inputs.certificate }}` | `contents: read`, `actions: read` | runs `.github/workflows/prepare-play-hsm/version.py` with `PLAY_UPLOAD_HSM_RUN_BASE` in its environment |
| `build` | `${{ !inputs.certificate }}` | `contents: read` | runs `.github/workflows/prepare-play-hsm/check-bundle.sh` |
| `sign` | `${{ !cancelled() && (inputs.certificate \|\| (needs.version.result == 'success' && needs.build.result == 'success')) }}` | `id-token: write` | §4.2; `timeout-minutes: 15` |
| `release-link` | `${{ !inputs.certificate }}` (and by default only after `sign` succeeded) | `{}` | the summary's table names `prepare-play-hsm run #‹r›` |

`needs` stay as in the old workflow (`sign` needs `version` and `build`). Every `uses:` is pinned to a full commit SHA
with a version comment, the old workflow's pins are reused, no `run:` contains `${{`, inline scripts have at most 5
lines, every job has `timeout-minutes`. The input is not the version (prepare-play M4) and reaches no script through
`${{` in a `run:`.

### 4.2 The job `sign`

Steps, in order:

1. *Bundle mode only* (`if: ${{ !inputs.certificate }}`): `actions/download-artifact` of `play-bundle-unsigned` to
   `unsigned`, as the old workflow.
2. **Check the HSM settings** (inline Bash, env `PROVIDER: ${{ vars.PLAY_UPLOAD_HSM_PROVIDER }}`): fails with
   `::error::PLAY_UPLOAD_HSM_PROVIDER of the environment google-play is not a Workload Identity provider name. See
   TECHNICAL.md, Signing with the Cloud HSM key.` unless it matches
   `^projects/[0-9]{1,20}/locations/global/workloadIdentityPools/[a-z0-9-]{4,32}/providers/[a-z0-9-]{4,32}$`.
3. **`google-github-actions/auth@9f7340860df7cdfaba9f643d21e26ff0024a5e77 # v3.1.0`**, `id: auth`, with
   `workload_identity_provider: ${{ vars.PLAY_UPLOAD_HSM_PROVIDER }}`, `create_credentials_file:
   ${{ !inputs.certificate }}`, `export_environment_variables: ${{ !inputs.certificate }}` and the defaults
   otherwise (no `service_account`, `cleanup_credentials: true`). In bundle mode it writes the credentials file, sets
   `GOOGLE_APPLICATION_CREDENTIALS` for the later steps and removes the file in its post step. In certificate mode it
   writes no file; the action uses only its output `auth_token`, which `auth` always sets.
   This is the default (variant A). M19 allows either variant; the implementation may use variant B (below) instead,
   and the pull request body says which variant it uses and why.
4. **`$/.github/actions/sign-bundle-hsm`** with:
   `MODE` (`certificate` or `bundle`, from an expression on `inputs.certificate`), `APPLICATION_ID`,
   `VERSION_CODE`, `VERSION_NAME` (from `version`; empty in certificate mode), `KEY_RING:
   ${{ vars.PLAY_UPLOAD_HSM_KEY_RING }}`, `KEY: ${{ vars.PLAY_UPLOAD_HSM_KEY }}`, `CERTIFICATE:
   ${{ vars.PLAY_UPLOAD_HSM_CERTIFICATE }}`, `DEVELOPER_NAME: ${{ vars.DEVELOPER_NAME }}`, `AUTH_TOKEN:
   ${{ steps.auth.outputs.auth_token }}`.
5. *Bundle mode only*: `actions/upload-artifact` of `signed/*.aab` as `keltkey-play-‹versionName›`, 30 days, as the
   old workflow.

No checkout, no Gradle, no cache, no `setup-java`: `jarsigner` and `keytool` are the runner's preinstalled JDK's
(play-release-build M14).

**Variant B, the credentials in the action's own code (M19).** Step 3 is left out. The action gets the input
`PROVIDER: ${{ vars.PLAY_UPLOAD_HSM_PROVIDER }}` (same pattern as step 2; message names
`PLAY_UPLOAD_HSM_PROVIDER`) instead of `AUTH_TOKEN`, and reads `ACTIONS_ID_TOKEN_REQUEST_URL` and
`ACTIONS_ID_TOKEN_REQUEST_TOKEN` from its environment (missing: "No OIDC token: the job sign needs the permission
id-token: write."). It first writes `::add-mask::` for the request token. The OIDC audience is
`https://iam.googleapis.com/‹PROVIDER›`, the STS audience `//iam.googleapis.com/‹PROVIDER›` (the values `auth` uses).

- *Bundle mode:* the action writes `$RUNNER_TEMP/kmsp11/credentials.json`, mode `0600`, through `JSON.stringify`:
  `{"type":"external_account","audience":‹STS audience›,"subject_token_type":"urn:ietf:params:oauth:token-type:jwt",
  "token_url":"https://sts.googleapis.com/v1/token","credential_source":{"url":‹request URL›&audience=‹OIDC audience,
  URL-encoded›,"headers":{"Authorization":"Bearer ‹request token›"},"format":{"type":"json",
  "subject_token_field_name":"value"}}}`, the format of §14 item 1, and sets `GOOGLE_APPLICATION_CREDENTIALS` to it
  in the child environment only. `post.mjs` removes it with the folder.
- *Certificate mode:* `GET ‹request URL›&audience=‹OIDC audience›` with `Authorization: Bearer ‹request token›` gives
  the GitHub token (`value`); `POST https://sts.googleapis.com/v1/token` with `Content-Type: application/json` and the body
  `{"audience":‹STS audience›,"grantType":"urn:ietf:params:oauth:grant-type:token-exchange","requestedTokenType":"urn:ietf:params:oauth:token-type:access_token","scope":"https://www.googleapis.com/auth/cloud-platform","subjectTokenType":"urn:ietf:params:oauth:token-type:jwt","subjectToken":‹GitHub token›}`
  (the request `auth` sends) gives `access_token`. Both tokens are masked with `::add-mask::` before anything else is written.
  HTTP failures follow §7.5's last paragraph; an STS refusal is the row *`auth`* of §11.

Everything else of the job and the action is the same in both variants. The rest of this design describes
variant A; where it says "the token of `auth`" variant B uses its own access token.

### 4.3 Settings (T7)

| Name | Kind | Value |
|---|---|---|
| `PLAY_UPLOAD_HSM_PROVIDER` | variable of the environment | output `workload_identity_provider` of the configuration |
| `PLAY_UPLOAD_HSM_KEY_RING` | variable of the environment | output `key_ring` (`projects/‹id›/locations/‹location›/keyRings/‹ring›`) |
| `PLAY_UPLOAD_HSM_KEY` | variable of the environment | output `key` (the key's id, for example `upload`) |
| `PLAY_UPLOAD_HSM_CERTIFICATE` | variable of the environment | the PEM from the certificate-mode run (§7.5) |
| `PLAY_UPLOAD_HSM_RUN_BASE` | repository variable (job `version` has no environment) | above every run number the old workflow reaches; upstream for example 1000 |

None is secret. Environment variables, unlike repository variables, reach only jobs in the environment. The run
base belongs to the family `PLAY_UPLOAD_HSM_*` (M25) although it is a repository variable, because only the HSM
workflow reads it.

## 5. `version.py` of the HSM workflow (M22, M23, T2)

The copy keeps every function and rule of the old script (prepare-play §5) and changes:

1. **Run base.** `PLAY_UPLOAD_HSM_RUN_BASE` is read with the old `offset()` rules (empty is 0; otherwise `[0-9]+`, else
   fails naming the variable). `count = run base + run number`. `versionCode = code offset + count` (same limits
   and messages, the message naming both parts: `(PLAY_VERSION_CODE_OFFSET ‹o› + PLAY_UPLOAD_HSM_RUN_BASE ‹b› + run number
   ‹r›)`), `n = count − VERSION_RUN_OFFSET` (must be 1 or more).
2. **The old workflow's runs.** Before the tag check:
   `GET ‹api›/repos/‹repository›/actions/workflows/prepare-play.yml/runs?per_page=1` with the job's token. 200: the
   first run's `run_number` (0 when `workflow_runs` is empty); 404: 0 (the file does not exist, for example in a fork
   that removed it); anything else, or a body without an integer `run_number`, fails ("Could not read the runs of
   prepare-play.yml: …"). When that number is ≥ the run base the run fails:
   `prepare-play.yml has reached run #‹r›, which is not below PLAY_UPLOAD_HSM_RUN_BASE ‹b›, so the versions of the two
   workflows could repeat. Set PLAY_UPLOAD_HSM_RUN_BASE above ‹r› (with room for the changeover). See TECHNICAL.md,
   Changeover.` The runs are listed newest first, so the first run has the highest number.
3. **Texts.** "prepare-play" becomes "prepare-play-hsm" in the error messages (the ref check), the release form's
   body (`Prepared by [prepare-play-hsm run #‹r›](…)`), the `User-Agent` and the docstring. The summary gets a row
   `| Run base | ‹b› (PLAY_UPLOAD_HSM_RUN_BASE) |`, and its rows *versionCode* and *n* name the base.

Everything else (kinds, the date, the tag names, the tag check, the outputs, failures without an output) is
unchanged. The job's `actions: read` covers the new request.

**Why this keeps the numbers apart (R4.4).** For an old run r and an HSM run h, the old `versionCode` is o + r and
the HSM one o + b + h ≥ o + b + 1. With r < b they differ, and so do their n (r − v and b + h − v). Tags of the same
kind and date differ because n differs; tags of different kinds never match. The check of item 2 sees only the
old runs started before the HSM run; the guarantee therefore rests on a base with room for the changeover, which
`TECHNICAL.md` says. Changing `VERSION_RUN_OFFSET` or `PLAY_VERSION_CODE_OFFSET` during the changeover changes both
workflows' numbers; `TECHNICAL.md` says not to.

## 6. The configuration `infra/play-signing/` (M6, M10–M17, M29, T8–T11)

### 6.1 Variables

| Variable | Type | Default | Validation |
|---|---|---|---|
| `project_id` | string | — | `^[a-z][a-z0-9-]{4,28}[a-z0-9]$` |
| `location` | string | — (upstream `europe`) | non-empty, `^[a-z0-9-]+$` |
| `state_bucket` | string | — | Cloud Storage bucket name, `^[a-z0-9][a-z0-9_-]{1,61}[a-z0-9]$` (globally unique; upstream for example `‹project_id›-tfstate`) |
| `state_bucket_location` | string | — (upstream `EU`) | non-empty |
| `github_repository` | string | — | `owner/name`, `^[A-Za-z0-9-]+/[A-Za-z0-9._-]+$`, exactly as `gh api repos/‹owner›/‹name› --jq .full_name` prints it: the condition compares it with `job_workflow_ref` case-sensitively, so another case refuses every token |
| `github_repository_id` | string | — | digits only (`gh api repos/‹owner›/‹name› --jq .id`) |
| `key_ring` | string | `play-signing` | `^[A-Za-z0-9_-]{1,63}$` |
| `key` | string | `upload` | as `key_ring` |
| `pool_id` | string | `github` | `^[a-z0-9-]{4,32}$` |
| `provider_id` | string | `github-actions` | `^[a-z0-9-]{4,32}$` |

Values are set in a local, uncommitted `terraform.tfvars` (both tools read it); `terraform.tfvars.example` shows the
fields with placeholders and upstream's location.

### 6.2 Resources (`main.tf`)

- `google_project_service.api`, `for_each` over `serviceusage.googleapis.com`, `cloudresourcemanager.googleapis.com`,
  `cloudkms.googleapis.com`,
  `iam.googleapis.com`, `sts.googleapis.com` and `storage.googleapis.com`, each with `disable_on_destroy = false`. `iamcredentials.googleapis.com` is not enabled:
  without a service account nothing is impersonated.
- `google_storage_bucket.state`: `location = var.state_bucket_location`, `uniform_bucket_level_access = true`,
  `public_access_prevention = "enforced"`, `versioning { enabled = true }`, `force_destroy = false`, a lifecycle rule
  deleting non-current versions after 10 newer ones exist, `lifecycle { prevent_destroy = true }` with the postcondition of §6.4. No IAM binding of its own: the bucket is
  private (public access prevention), and only principals with a basic role on the project can read it, which here
  are only the owner and Google's service agents (check 444) (M11).
- `data "google_project" "this" {}`: the provider's project (`var.project_id`), for its `number` in the bucket's
  postcondition (§6.4). It has no `depends_on`: the API it calls, `cloudresourcemanager.googleapis.com`, is turned
  on by the bootstrap (§6.4 step 2), so both tools read it at plan time and the postcondition is checked in the
  first plan.
- `google_kms_key_ring.ring` in `var.location`.
- `google_kms_crypto_key.upload`: `purpose = "ASYMMETRIC_SIGN"`, `version_template { algorithm =
  "RSA_SIGN_PKCS1_4096_SHA256", protection_level = "HSM" }`, `destroy_scheduled_duration = "2592000s"` (30 days),
  `lifecycle { prevent_destroy = true }` (M15). No rotation (asymmetric keys do not rotate). Cloud KMS keys are never
  exportable; an HSM key's material never leaves the HSM.
- `google_iam_workload_identity_pool.github` (id `var.pool_id`) and
  `google_iam_workload_identity_pool_provider.github` (id `var.provider_id`): issuer `https://token.actions.githubusercontent.com`, attribute mapping `google.subject = assertion.sub`,
  `attribute.repository_id = assertion.repository_id`, `attribute.environment = assertion.environment`,
  `attribute.job_workflow_ref = assertion.job_workflow_ref`, `attribute.ref = assertion.ref`, and the condition

  ```
  assertion.repository_id == "‹github_repository_id›"
  && assertion.environment == "google-play"
  && assertion.job_workflow_ref == "‹github_repository›/.github/workflows/prepare-play-hsm.yml@" + assertion.ref
  && (assertion.ref == "refs/heads/main" || assertion.ref.startsWith("refs/heads/diagnostic/"))
  ```

  built with `format()` from the variables. The condition names the workflow file; the cleanup that renames it
  changes this condition.
- `google_project_iam_custom_role.signer` (`playUploadSigner`) with the four permissions of §3 item 4.
- `google_kms_key_ring_iam_member.signer`: that role for the `principalSet` of §3 item 3. No other IAM resource.
- `google_project_iam_audit_config.kms`: service `cloudkms.googleapis.com`, log types `DATA_READ` and `DATA_WRITE`
  (M29).

Every other managed resource `depends_on` `google_project_service.api`; the data source does not. The bucket and the two APIs that the bootstrap
creates by hand are imported (§6.4).

### 6.3 Outputs (`outputs.tf`)

`workload_identity_provider` (the provider's full `name`), `key_ring` (its `id`), `key` (`var.key`),
`state_bucket`. `TECHNICAL.md` maps them to §4.3.

### 6.4 Backend and bootstrap (M11, M32, T9)

`backend.tf` holds `terraform { backend "gcs" { prefix = "play-signing" } }`; the bucket name is given at `init`
(`-backend-config=bucket=‹state_bucket›`), so a fork needs no code change. There is no override file, no local
state and no `-migrate-state`: the state lies in the bucket from the first `apply` on.

`imports.tf` holds three `import` blocks, with ids built only from variables (known at plan time):

```hcl
import {
  to = google_project_service.api["serviceusage.googleapis.com"]
  id = "${var.project_id}/serviceusage.googleapis.com"
}
import {
  to = google_project_service.api["cloudresourcemanager.googleapis.com"]
  id = "${var.project_id}/cloudresourcemanager.googleapis.com"
}
import {
  to = google_storage_bucket.state
  id = "${var.project_id}/${var.state_bucket}"
}
```

The APIs of §6.2 are one `google_project_service.api` with `for_each` over the set of the six service names, so the
`to` addresses are static. Both tools accept this: `import` blocks exist since Terraform 1.5 and in every OpenTofu release (1.6 on), an
`id` expression that refers to variables since Terraform 1.6 and OpenTofu 1.6 (§14 item 12), and `required_version
= ">= 1.10.0"` lies above both. An `import` block is idempotent in both tools: once the resource is in the state it
plans no further import, so the blocks stay in the code and a fork uses the same file. The project and its billing
link are not imported (M12); the provider takes the project from `var.project_id`.

The bootstrap, documented in `TECHNICAL.md` for upstream and forks (the only changes inside the project that the
configuration does not make; the configuration then imports and manages all three):

1. `gcloud auth login` and `gcloud auth application-default login` with the maintainer's account (the project's
   owner).
2. `gcloud services enable serviceusage.googleapis.com cloudresourcemanager.googleapis.com --project ‹project_id›`,
   then `gcloud auth application-default set-quota-project ‹project_id›`, so that the provider's calls are billed
   to the project and its first calls find these two APIs on. (Enabling first: setting the quota project checks
   the caller's `serviceusage.services.use` on the project.)
3. The empty state bucket, one command: `gcloud storage buckets create gs://‹state_bucket› --project ‹project_id›
   --location ‹state_bucket_location› --uniform-bucket-level-access --public-access-prevention`. The command has no
   versioning flag; the first `apply` turns versioning on. If it reports that the Cloud Storage API is off, run
   `gcloud services enable storage.googleapis.com --project ‹project_id›` and repeat it; the configuration then takes
   that API over without an import, because enabling an enabled API succeeds.
4. `tofu init -backend-config=bucket=‹state_bucket›` (or `terraform init …`), then `tofu apply`: the plan shows
   *3 to import* and creates the rest; it also sets on the bucket what the manual step left out or got wrong
   (versioning, the lifecycle rule, uniform bucket-level access, public access prevention).
5. Later changes: the same `init` and `apply`. A second `apply` right after step 4 shows no changes.

**What the import cannot correct.** The bucket's location and its project are fixed when it is created.
- *Location:* a value of `state_bucket_location` that differs from the real bucket plans a replacement of
  `google_storage_bucket.state`, which `prevent_destroy` refuses, so the plan fails and nothing changes. The fix is
  the variable (set it to the bucket's real location) or *Starting again*.
- *Project:* the import does not notice a bucket in another project (the provider stores the import id's project
  unchecked and reads the bucket by its global name). The bucket therefore carries a postcondition:

  ```hcl
  lifecycle {
    prevent_destroy = true
    postcondition {
      condition     = tostring(self.project_number) == data.google_project.this.number
      error_message = "The state bucket is not in the project var.project_id; create it there (TECHNICAL.md, Signing with the Cloud HSM key)."
    }
  }
  ```

  A bucket in another project fails this postcondition at the first plan; the fix is *Starting again*. Postconditions exist in
  Terraform 1.2 and later and in every OpenTofu release.
- *Name:* the bucket's name is the backend's; another name in `state_bucket` makes the import fail unless a bucket
  of that name exists and is readable; `init` and the import must name the same bucket.
- *Starting again.* The backend writes an empty state object (`play-signing/default.tfstate`) at the first `init`.
  As long as `tofu state list` (or `terraform state list`) prints nothing, no `apply` has managed anything. If
  `gcloud storage ls --all-versions --recursive gs://‹state_bucket›` lists only `play-signing/default.tfstate`, the
  bucket is the one of step 3 and may be deleted: `gcloud storage rm --recursive gs://‹state_bucket›`, then step 3
  again with the right location and project, then `init` and `apply`. If it lists anything else, the bucket belongs
  to something else: do not delete it; remove only `gs://‹state_bucket›/play-signing/default.tfstate` (and
  `default.tflock`, if present) and continue with a new name. The name is free again within seconds; a bucket of
  the same name in another location may answer 404 for up to 10 minutes after the deletion (§14 item 17); after a
  change of location, wait 10 minutes after the deletion before `init`. With a new name in `state_bucket` instead,
  run `init -reconfigure -backend-config=bucket=‹state_bucket›`. As soon as the state lists resources, do not
  delete the bucket; for a wrong location, set `state_bucket_location` to the bucket's real location.

The project id itself and the billing link stay outside the configuration (M12).

**Protection.** `google_storage_bucket.state` has `lifecycle { prevent_destroy = true }` and `force_destroy =
false`, like the key (M15), so neither `apply` nor `destroy` can delete the bucket with the state; versioning keeps
the earlier states.

**Failures.** `init` cannot read the bucket (missing, wrong name, no access): the tool's error, nothing changed; fix
step 3 or the login and run again. The plan cannot import (bucket or API not found, API not enabled): the tool's
error, nothing changed; repeat step 2 or 3. The plan fails on `prevent_destroy`: see above. `apply` fails partway
(for example billing not linked): the state in the bucket keeps what was created; fix and run `apply` again.

### 6.5 The lock file (M10, T10)

`.terraform.lock.hcl` is committed with OpenTofu's entry for `registry.opentofu.org/hashicorp/google`, created with
`tofu providers lock -platform=linux_amd64 -platform=darwin_amd64 -platform=darwin_arm64 -platform=windows_amd64`.
The two tools record different registry addresses; Terraform's `init` changes the file to its own entry for
`registry.terraform.io/hashicorp/google`. `TECHNICAL.md` says not to commit that change (`git restore
.terraform.lock.hcl`). CI runs
`tofu init -backend=false -lockfile=readonly`, so a lock file that does not match fails the job.

`versions.tf`: `required_version = ">= 1.10.0"` (both tools are 1.x), `google = { source = "hashicorp/google",
version = "~> 8.12" }`. `providers.tf`: `provider "google" { project = var.project_id }`, so every resource lies in
the project without its own `project` argument.

### 6.6 `.gitignore`

```
# --- OpenTofu / Terraform (infra/play-signing) ---
.terraform/
*.tfstate
*.tfstate.*
terraform.tfvars
```

## 7. The action `.github/actions/sign-bundle-hsm/` (M19, M20, M24–M26, T4–T6)

### 7.1 Files

`action.yml` (`using: node24`, `main: sign-bundle-hsm.mjs`, `post: post.mjs`, `post-if: always()`),
`sign-bundle-hsm.mjs`, `post.mjs` (removes `$RUNNER_TEMP/kmsp11/` with `force`, loads no code of the main file),
`sign-bundle-hsm.test.mjs`. It imports nothing from `sign-bundle` or `sign`; helpers it needs (`escapeData`,
`command`, `isAppId`, `isVersionCode`, `isVersionName`, `childEnv`, `pemBlocks`, `jarVerified`, `codeCell`,
`cnCell`, the tool call wrapper) are copied (play-release-build T10). The download goes through the runner image's `curl` (a tool like `tar`), the KMS REST calls
and, in variant B (§4.2), the OIDC and STS calls through an injectable `fetch`, so the tests need no network.

### 7.2 Inputs and validation

| Input | Mode | Rule; on failure one `::error::`, exit 1, nothing signed |
|---|---|---|
| `MODE` | both | `bundle` or `certificate` |
| `APPLICATION_ID`, `VERSION_CODE`, `VERSION_NAME` | bundle | as `sign-bundle` (app id pattern, 1–2100000000, version name pattern) |
| `KEY_RING` | both | `^projects/[a-z][a-z0-9-]{4,28}[a-z0-9]/locations/[a-z0-9-]+/keyRings/[A-Za-z0-9_-]{1,63}$`; message names `PLAY_UPLOAD_HSM_KEY_RING` |
| `KEY` | both | `^[A-Za-z0-9_-]{1,63}$`; names `PLAY_UPLOAD_HSM_KEY` |
| `CERTIFICATE` | bundle: required; certificate: optional | exactly one PEM certificate block, parsed by `X509Certificate`, an RSA public key of 4096 bits; names `PLAY_UPLOAD_HSM_CERTIFICATE` and, when empty, says to run certificate mode first. When not empty, the rule applies in both modes; in certificate mode a malformed value fails with the rule's message and creates nothing |
| `DEVELOPER_NAME` | certificate | not blank; the CN `‹DEVELOPER_NAME› upload key (Cloud HSM)` at most 64 characters (X.520's limit) |
| `AUTH_TOKEN` | certificate, variant A | not blank |
| env `GOOGLE_APPLICATION_CREDENTIALS` | bundle, variant A | names an existing file; else "No Google credentials: the step google-github-actions/auth did not run." |
| `PROVIDER`, env `ACTIONS_ID_TOKEN_REQUEST_URL`, `ACTIONS_ID_TOKEN_REQUEST_TOKEN` | both, variant B | as §4.2 variant B |

Inputs are never trimmed. The values become file contents only through `JSON.stringify` (§7.3), never through a
shell.

### 7.3 Bundle mode

1. Check the artifact holds exactly `unsigned/app-release.aab` (as `sign-bundle`).
2. **The library.** `curl` (HTTPS only, also after redirects) `https://github.com/GoogleCloudPlatform/kms-integrations/releases/download/pkcs11-v1.9/libkmsp11-1.9-linux-amd64.tar.gz`
   (redirects followed, 60 s timeout) into `$RUNNER_TEMP/kmsp11/`; its SHA-256 must equal the constant of T5, else
   "libkmsp11 has SHA-256 ‹x›, expected ‹y›; nothing was signed." Extract with `tar -xzf` (execFile) and use
   `libkmsp11-1.9-linux-amd64/libkmsp11.so`.
3. **The library's configuration** `$RUNNER_TEMP/kmsp11/kms.yaml`, mode `0600` (the library requires that only the
   owner can write it), as JSON, which YAML accepts:
   `{"tokens":[{"key_ring":‹KEY_RING›,"certs":[‹CERTIFICATE›]}]}`. `generate_certs` stays off and
   `allow_software_keys` stays off, so the library offers only HSM keys and only with this certificate. The
   SunPKCS11 configuration `$RUNNER_TEMP/kmsp11/pkcs11.cfg`: `name = kms` and `library = ‹path›`.
4. **The key store.** `keytool -list -rfc -keystore NONE -storetype PKCS11 -addprovider SunPKCS11 -providerArg
   ‹cfg› -storepass:env KMSP11_PIN` with `KMS_PKCS11_CONFIG` set (the library ignores the PIN; `KMSP11_PIN` is a
   fixed dummy). SunPKCS11 lists a private key only with a matching certificate, and the library exposes the given
   certificate only alongside the key whose public key it matches. Exactly one entry, aliased `‹KEY›`, whose
   certificate's SHA-256 equals the configured certificate's, else: "The HSM key ‹KEY› in ‹KEY_RING› does not match
   PLAY_UPLOAD_HSM_CERTIFICATE." A failed `keytool` prints its
   output (it holds no secret) and "Could not reach the HSM key; check the settings PLAY_UPLOAD_HSM_* and the
   configuration's permissions."
5. **Sign.** `jarsigner -keystore NONE -storetype PKCS11 -addprovider SunPKCS11 -providerArg ‹cfg› -storepass:env
   KMSP11_PIN -sigalg SHA256withRSA -digestalg SHA-256 -signedjar signed/‹APPLICATION_ID›-‹VERSION_NAME›.aab
   unsigned/app-release.aab ‹KEY›`.
6. **Verify** as `sign-bundle`: `jarsigner -verify` with "jar verified.", `keytool -printcert -rfc -jarfile`, exactly
   one signer, equal to the configured certificate.
7. A failure deletes `signed/`, so nothing is uploaded. The summary (§7.6) is written also after a failure.

The child environment is `childEnv` (no `INPUT_*`, no `ACTIONS_*`) plus `KMS_PKCS11_CONFIG` and `KMSP11_PIN`; it
keeps `GOOGLE_APPLICATION_CREDENTIALS`.

### 7.4 Why `jarsigner` sees the right certificate

`libkmsp11` matches each certificate of `certs` to the key whose DER public key equals the certificate's and
exposes it with the key version's `CKA_ID` and the key's id as `CKA_LABEL` (source `object_loader.cc`, `object.cc`
of release 1.9). The JDK's key store lists one entry for each key version that has a certificate, aliased by the label. Because the
configuration creates exactly one key version and `skip_initial_version_creation` stays off, the alias `‹KEY›` is
unique. Only the version whose public key matches the configured certificate has a certificate, so signing uses the
version Play registered.

### 7.5 Certificate mode (M24, M26, T6)

1. `GET https://cloudkms.googleapis.com/v1/‹KEY_RING›/cryptoKeys/‹KEY›/cryptoKeyVersions?filter=state%3DENABLED`
   with `Authorization: Bearer ‹AUTH_TOKEN›`: exactly one version, with `algorithm` `RSA_SIGN_PKCS1_4096_SHA256` and
   `protectionLevel` `HSM`, else it fails naming what differs.
2. `GET …/cryptoKeyVersions/‹v›/publicKey`: the PEM, parsed with `createPublicKey`.
3. If `CERTIFICATE` is set and its public key equals this key: fail, "PLAY_UPLOAD_HSM_CERTIFICATE already belongs to
   this key; nothing was created. To replace it, delete the variable first." If it is set and does not match, the
   summary says so and the run continues.
4. Build the to-be-signed certificate (DER, X.509 v3): a 16-byte random positive serial; signature algorithm
   `sha256WithRSAEncryption`; issuer = subject = one RDN `CN` as UTF8String; validity from now (seconds, UTC) to the
   same moment 30 years later, `UTCTime` before 2050 and `GeneralizedTime` from 2050 on; the key's
   SubjectPublicKeyInfo; one extension, Subject Key Identifier (SHA-1 of the public key's bit string).
5. `POST …/cryptoKeyVersions/‹v›:asymmetricSign` with `{"digest":{"sha256":"‹base64 SHA-256 of the TBS›"}}`; the
   answer's `signature` completes the certificate.
6. Check: `new X509Certificate(der)` parses, `verify(publicKey)` is true, its public key equals the key's, its
   subject is the CN. Else fail; nothing is shown as a certificate.
7. The summary shows the PEM in a code block, its SHA-256 in Play Console format, the subject and the validity, and
   the next steps: set `PLAY_UPLOAD_HSM_CERTIFICATE` to the PEM, start a trial run, then upload the PEM in Play
   Console's upload key reset. Nothing else is written; no artifact.

HTTP failures (status not 2xx, network error, body without the expected fields) fail with the method, the status
and Google's `error.message`, never the token.

### 7.6 The summary (bundle mode)

As `sign-bundle`'s, with the title `### Upload signature of ‹file›` and the rows *Version*, *Branch*, *Upload
certificate CN*, *Upload certificate SHA-256 (Play Console format)*, *HSM key* (`‹KEY_RING›/cryptoKeys/‹KEY›`) and
*Signed* (`yes, with jarsigner and the Cloud HSM key (SHA256withRSA, SHA-256)` or `— (not signed: ‹reason›)`). The
fingerprint's log line follows as in `sign-bundle`.

## 8. `tests.yml` and `changes.sh` (M30, T13)

| Job | Runs when | Command |
|---|---|---|
| `play-hsm-version` | `.github/workflows/prepare-play-hsm/version(-test)?.py` changed | `python3 .github/workflows/prepare-play-hsm/version-test.py` |
| `play-hsm-bundle-check` | `.github/workflows/prepare-play-hsm/check-bundle(-test)?.sh` changed | `.github/workflows/prepare-play-hsm/check-bundle-test.sh` |
| `sign-bundle-hsm` | `.github/actions/sign-bundle-hsm/` changed | `type -P jarsigner keytool tar && node --test .github/actions/sign-bundle-hsm/sign-bundle-hsm.test.mjs` |
| `play-signing-infra` | `infra/play-signing/` changed | `opentofu/setup-opentofu@a1320f892987e89d278cc92dc5adc984fb93aca4 # v2.0.2` with `tofu_version: 1.13.13` and `tofu_wrapper: false`; then in `infra/play-signing/`: `tofu fmt -check -recursive`, `tofu init -backend=false -lockfile=readonly -input=false`, `tofu validate` |

Each like the existing jobs: `needs: changes`, `contents: read`, a timeout, the output of `changes`, and its id in
the `needs` and the result check of `tests`. Every test runs when `tests.yml` or `.github/workflows/tests/` changed,
as today.

## 9. Documentation (M7, M27, M28, T12)

### 9.1 `TECHNICAL.md`, *Release procedure (Google Play)*

- **First paragraph:** one sentence: `prepare-play` is replaced by `prepare-play-hsm`, which signs with a key in
  Google Cloud HSM, once Play shows that key as the upload key (see *Changeover*).
- **New subsection *Signing with the Cloud HSM key*** after *The first upload*:
  - What it is (§1, §3 in prose): the key cannot be exported; of all GitHub jobs, only the job `sign` of
    `prepare-play-hsm` in `google-play`, after the approval, can sign; the configuration grants the signing right to no
    person, but the project's owner can sign through the basic role *Owner* and can grant the right to anyone (§3);
    each signature is in the audit log (*Logging › Logs Explorer*, service `cloudkms.googleapis.com`,
    method `AsymmetricSign`).
  - The differences from `prepare-play`: the run base and its rule, the input *certificate*, no secrets, the
    variables of §4.3.
  - *One-time setup*: (1) create a Google Cloud project and link billing, signed in with the Play developer account's
    Google account; (2) install OpenTofu (tested by CI) or Terraform (not tested by CI) and `gcloud`; (3)
    `terraform.tfvars` from the example; (4) the bootstrap of §6.4 (the two APIs and the empty bucket by
    hand, then `init` and the first `apply`, which imports them), with the commands of both tools written out as in
    the table below, and what the import cannot correct; (5) the environment's
    variables from the outputs, and `PLAY_UPLOAD_HSM_RUN_BASE`; (6) a run in certificate mode, then
    `PLAY_UPLOAD_HSM_CERTIFICATE`; (7) a trial run on `diagnostic/‹topic›`, whose bundle is not uploaded; (8) in Play
    Console, on the app signing page (*Manage Play app signing*), *Request upload key reset*, reason "migration to
    HSM", with the PEM of step 6 as the new upload certificate.
  - The commands of the bootstrap and of later changes, run in `infra/play-signing/`. The `gcloud` commands of
    §6.4 steps 1–3 are the same for both tools:

    | Step (§6.4) | OpenTofu | Terraform |
    |---|---|---|
    | 4, first `init` | `tofu init -backend-config=bucket=‹state_bucket›` | `terraform init -backend-config=bucket=‹state_bucket›` |
    | 4, first `apply` (imports) | `tofu apply` | `terraform apply` |
    | 5, later changes | `tofu init -backend-config=bucket=‹state_bucket›`, then `tofu apply` | `terraform init -backend-config=bucket=‹state_bucket›`, then `terraform apply` |
    | the values for §4.3 | `tofu output` | `terraform output` |

  - The lock file note of §6.5; protection: the key cannot be destroyed by `apply`, and a destroyed version is kept
    30 days.
  - *Changeover*: until Play shows the new upload key as active, releases use `prepare-play`; from then on only
    `prepare-play-hsm`. Set `PLAY_UPLOAD_HSM_RUN_BASE` above the old workflow's run number with room for the changeover;
    do not change `PLAY_VERSION_CODE_OFFSET` or `VERSION_RUN_OFFSET` until the cleanup; a run of `prepare-play-hsm`
    fails while the old workflow's latest run number has reached the base. A branch `diagnostic/‹topic›` for the HSM
    workflow must contain `prepare-play-hsm.yml`.
  - *When a run of `prepare-play-hsm` fails*: the failures of §11 that are new, with their fix.
- ***The first upload:*** one sentence (T12): a new app id uses `prepare-play-hsm` with the setup above (without the
  upload key reset: the first upload registers the HSM certificate).
- **Other sections:** the paragraph on `prepare-play.yml` under *CI* gets one sentence on `prepare-play-hsm.yml`; the
  `tests.yml` paragraph names the four new jobs; the *Specs* table gets the row `cloud-hsm-signing`.

### 9.2 `FORKING.md`

- **Top:** a fork that does not publish, and only runs KeltKey on the forker's own phones, may stay with the dev
  build, if the forker consciously decides so; its app id may name a domain that is not registered, and it needs no
  Google Cloud and no HSM.
- **Step 1:** for such a fork, a name that can never be registered, for example under `.internal` (`internal.example.keltkey`
  names `example.internal`); its own proof-of-possession check (step 6) then fails, and the forker may merge the
  pull request anyway; such a folder cannot be sent upstream.
- **Step 7, publishing:** the paragraph describes the HSM path only: the one-time setup of *Signing with the Cloud
  HSM key*, the environment `google-play` with its deployment branches, the rulesets, release immutability; no
  upload keystore. `PLAY_UPLOAD_HSM_RUN_BASE` may stay unset.
- **Step 9, the table:** the row *release* says "the HSM key, by the job `sign` of `prepare-play-hsm.yml`".

### 9.3 `TESTS.md`

Checks 442–452 (§13) in a new group *Signing with the Cloud HSM key*, and the summary row of the feature.
`README.md` does not change: it names no workflow.

## 10. Inputs and invariants

| Invariant | Owner | Why there |
|---|---|---|
| Of all GitHub jobs, only `sign` of `prepare-play-hsm.yml` in `google-play` on `main`/`diagnostic/*` can sign | Google Cloud: the provider's condition and the key ring's IAM binding | it is enforced where the key is, independent of any workflow file |
| The maintainer approves each signing | GitHub: the environment's required reviewers | prepare-play M3, unchanged |
| The bundle's signer is the registered upload certificate | the action (§7.3 steps 4 and 6) | a wrong certificate is caught before upload, not by Play |
| The library is the reviewed release | the action's SHA-256 constant | the download source is outside the repository |
| `versionCode` and tags do not repeat across the two workflows | `version.py` (run base and check) and the documented base | the old workflow cannot change (M9) |
| The key survives `apply` and accidents | the configuration (`prevent_destroy`) and Cloud KMS (30-day delay) | |
| The state is private and versioned | the configuration (bucket settings, applied to the hand-made bucket by the import, §6.4) | M11, M32: mistakes of the manual step are corrected through HCL |

## 11. Error handling

| Operation | Failure | Recoverable? | Caller gets | Logged |
|---|---|---|---|---|
| `version.py`: run base | not digits | yes, fix the variable | one `::error::`, no output, run fails before build | annotation |
| `version.py`: old runs | API not 200/404, bad body | yes, new run | `::error::` | annotation |
| `version.py`: old run ≥ base | — | yes, raise the base | `::error::` of §5 | annotation |
| check of the provider | variable missing or malformed | yes | `::error::` naming it | annotation |
| `auth` (variant A) or the STS exchange (variant B) | STS refuses the token (condition, provider, pool) | yes, fix the configuration | auth's error, or `::error::` with method, status and Google's message; job fails | annotation |
| download of `libkmsp11` | network, non-200, timeout | transient: new run | `::error::` with status | annotation |
| `libkmsp11` SHA-256 | differs | no (needs review of a new release) | `::error::` of §7.3 | annotation |
| `keytool -list` | library cannot initialise (credentials, permission, network) | yes | its output plus `::error::` | log and annotation |
| key/certificate match | no entry, several, other fingerprint | yes, fix the variable or the key ring | `::error::` of §7.3 | annotation |
| `jarsigner` sign | KMS error, timeout | transient: new run | its output plus `::error::` | log |
| verify | not verified, signer count ≠ 1, other signer | no (a defect) | `::error::`, `signed/` deleted | annotation |
| certificate mode: REST | non-2xx, network | yes | `::error::` with method, status, Google's message | annotation |
| certificate mode: key | not exactly one enabled HSM RSA 4096 version | yes, fix the key | `::error::` | annotation |
| certificate mode: result | does not verify | no (a defect) | `::error::` | annotation |
| any unexpected exception | — | — | `::error::The sign action failed: ‹message›`, stack on stderr | log |
| `apply` | API, billing, permissions | yes, run again | the tool's error | the tool |

No message and no log contains a token or the credentials file's content; the action never prints
`AUTH_TOKEN` (GitHub masks it too, as `auth` registers it as a secret); in variant B the action masks its own tokens
(§4.2).

## 12. Testing

### 12.1 `version-test.py` of the HSM workflow

All cases of the old test, adjusted to the run base, plus: base unset is 0; base `100` and run 3 give `versionCode`
offset + 103 and n 103 − run offset; base not digits fails naming `PLAY_UPLOAD_HSM_RUN_BASE`; old runs: empty list, 404,
latest below base pass; latest equal to and above base fail with the message of §5; 500 and a body without
`run_number` fail; the release form body and the messages name `prepare-play-hsm`; the summary shows the base.

### 12.2 Static checks

- `prepare-play-hsm.yml`: `permissions: {}` at the top; the only `write` is `id-token: write` in `sign`; `sign` is
  the only job with `environment:`; no `secrets.`; every `uses:` pinned to 40 hex characters apart from
  `$/.github/actions/sign-bundle-hsm`; no `${{` inside `run:`; every job has `timeout-minutes`.
- `git diff 9a02ed5 -- .github/workflows/prepare-play.yml .github/workflows/prepare-play/ .github/actions/sign-bundle/`
  is empty.
- `infra/play-signing/`: no `google_service_account`, exactly one `google_kms_key_ring_iam_member`, no other
  `*_iam_*` resource apart from the custom role and the audit config; exactly the three `import` blocks of §6.4, each
  `id` built only from variables; no `backend "local"` and no `*_override.tf`; `google_storage_bucket.state` and
  `google_kms_crypto_key.upload` have `prevent_destroy = true`.
- No file of this change mentions the secrets `PLAY_UPLOAD_KEYSTORE_BASE64`, `PLAY_UPLOAD_KEYSTORE_PASSWORD` or
  `PLAY_UPLOAD_KEY_ALIAS` apart from documentation of the old workflow.
- `google_storage_bucket.state` has `uniform_bucket_level_access = true`, `public_access_prevention = "enforced"`,
  `versioning { enabled = true }` and the postcondition of §6.4 comparing `project_number` with
  `data.google_project.this.number`; no `google_storage_bucket_iam_*` resource exists.
- `data.google_project.this` has no `depends_on`.
- The checks of the MUSTs in §16.

### 12.3 `sign-bundle-hsm.test.mjs` (`node:test`)

Fake `keytool`, `jarsigner`, `tar` and `curl` on `PATH` (as `sign-bundle.test.mjs`) and a fake `fetch`. Cases: each input
rule of §7.2; the download's SHA-256 mismatch and HTTP failure; the configuration file's content and mode `0600`
and that a value with quotes or newlines stays inside its JSON string; `keytool -list` with no entry, two entries,
another fingerprint; jarsigner failure; verify failures (not verified, two signers, other signer) delete `signed/`;
success writes the summary rows of §7.6; the child environment has no `INPUT_*` and keeps
`GOOGLE_APPLICATION_CREDENTIALS`; `post.mjs` removes the folder. Certificate mode with a local RSA 4096 key whose
signing the fake `fetch` does: the certificate verifies, has the CN, 30 years validity, `GeneralizedTime` for the
end, a positive serial; the refusal when the certificate is already the key's; a wrong algorithm or two versions
fail; HTTP errors give the message without the token. The DER encoder's lengths (short, 1-byte and 2-byte forms).
In variant B also: the credentials file's content and mode `0600`, and that it is not in the workspace; the
missing request variables; the OIDC request's audience and header; the STS request's fields; the masks written
before any other output; an STS refusal fails without the tokens.

### 12.4 What only Google Cloud, GitHub and Play can show

The STS exchange, the condition, `libkmsp11` against the real KMS, the audit log and Play's acceptance: §13.

## 13. Manual checks (T14)

In the order of M31, after the merge, each recorded in `TESTS.md`:

- **442** — the pull request's `tests` passes with the four new jobs.
- **443** — project and billing created; the manual steps 1–3 of §6.4 done (two APIs, quota project, empty bucket);
  `init` with the bucket, then the first `apply`: its plan shows *3 to import* (plus changes on the imported objects), it passes with the APIs of §6.2 and
  nothing else by hand, and it turns on the bucket's versioning; a second `apply` shows no changes; the state object
  `play-signing/default.tfstate` is in the bucket, which shows uniform access, public access prevention and
  versioning; the bucket's postcondition (§6.4) passes; no `terraform.tfstate` exists in `infra/play-signing/`.
- **444** — the key (M1): `gcloud kms keys describe` shows `ASYMMETRIC_SIGN`, `protectionLevel: HSM`, algorithm
  `RSA_SIGN_PKCS1_4096_SHA256` and no `importOnly: true`; `gcloud kms keys versions list` shows one version, and
  `gcloud kms keys versions describe` on it shows `protectionLevel: HSM`, no `importJob` (the key was generated
  inside Cloud KMS, not imported) and an `attestation` (Cloud HSM's statement that the HSM generated the key).
  The bindings (M3): `gcloud kms keyrings get-iam-policy` shows only the custom role for the `principalSet`;
  `gcloud kms keys get-iam-policy` shows no binding; `gcloud projects get-iam-policy` grants roles only to the
  maintainer's account (`roles/owner`) and to Google's service agents; no service account of the project exists.
- **445** — signed in as the owner, the REST method `cryptoKeys.testIamPermissions` on the key (`curl` with
  `gcloud auth print-access-token`) with `cloudkms.cryptoKeyVersions.useToSign` lists that permission, as
  `TECHNICAL.md` says (§3); no signature is made. The result is recorded either way. If it is not listed,
  `TECHNICAL.md` *Signing with the Cloud HSM key* is corrected in a follow-up pull request.
- **446** — the environment's variables and `PLAY_UPLOAD_HSM_RUN_BASE` set; the certificate-mode run on `main` waits for
  approval, then shows a PEM with the CN of M26 and 30 years; `openssl x509 -noout -text` on it shows a self-signed
  certificate; set `PLAY_UPLOAD_HSM_CERTIFICATE`.
- **447** — a second certificate-mode run fails with the message of §7.5 item 3.
- **448** — the trial run on `diagnostic/‹topic›`: `version` shows the base, `sign` signs, its summary's SHA-256
  equals that of 446; the bundle is not uploaded. (This is the first proof that `libkmsp11` works with the federated
  credentials; if `sign` fails there, stop and report before anything else.)
- **449** — (M29) `gcloud projects get-iam-policy` shows the `auditConfigs` entry for `cloudkms.googleapis.com` with
  `DATA_READ` and `DATA_WRITE`; the audit log shows the `AsymmetricSign` calls of 446 and 448 with the federated
  principal.
- **450** — (M3) `gcloud iam workload-identity-pools providers describe` shows the attribute condition of §6.2 with
  upstream's repository id and name; a certificate-mode run of `prepare-play-hsm` from a branch that is not
  `main` or `diagnostic/*` is refused by the environment's deployment branch rule (a bundle-mode run fails earlier,
  in `version`), and a token of the old workflow cannot be used (the old `sign` has no
  `id-token`; checked by reading the condition). *Optional extra step:* on a branch `diagnostic/‹topic›`, a
  throwaway workflow file with `on: push` (branches `diagnostic/**`), one job with `environment: google-play`,
  `permissions: id-token: write` and the `auth` step of §4.2 step 3 (provider `vars.PLAY_UPLOAD_HSM_PROVIDER`),
  pushed to that branch, is approved and fails at `auth` with STS's refusal; the branch is deleted afterwards.
- **451** — the upload key reset requested with the PEM and the reason "migration to HSM"; Play shows the new upload
  certificate as active; until then a release still works with `prepare-play`.
- **452** — the first release with `prepare-play-hsm` on `main`: Play Console accepts the bundle.

## 14. Facts (T15)

Verified while writing this spec (2026-12-24):

1. **`libkmsp11` accepts the federated credentials file.** Release 1.9 creates its gRPC credentials with
   `grpc::GoogleDefaultCredentials()` (`kmsp11/provider.cc`), which reads `GOOGLE_APPLICATION_CREDENTIALS`. A
   credentials file of type `external_account` with a URL credential source and no
   `service_account_impersonation_url`, the format `auth` writes for direct federation, was accepted by the library
   locally: `C_Initialize` passed credential creation and failed only at the network (the sandbox has no access to
   Google). The user guide's wording "service account credentials" predates federation. Proof against the real KMS
   is check 448.
2. **Cloud KMS supports direct Workload Identity Federation** (Google's *Identity federation: products and
   limitations*: Cloud Key Management Service, GA, no known limitations).
3. **Cloud HSM is available in the multi-region `europe`** (Cloud KMS *locations*: `europe`, multi-tenant Cloud HSM).
   No fallback to `europe-west3` is needed.
4. **The library exposes a fixed certificate:** the per-token option `certs` matches certificates to keys by public
   key; `generate_certs` (off by default) would create a new certificate at each start. Its JSON-style configuration
   with `certs` was parsed locally. SunPKCS11 with `-addprovider SunPKCS11 -providerArg` loads the library (JDK 25).
5. **Login is not needed:** the library ignores any PIN (user guide, `C_Login`).
6. **Mechanisms:** for `RSA_SIGN_PKCS1_4096_SHA256` the library offers `CKM_RSA_PKCS` and `CKM_SHA256_RSA_PKCS`, which
   SunPKCS11's `SHA256withRSA` uses; the library's own JCA test signs with `SHA256withRSA`.
7. **Quantum-safe keys are not usable for this today:** release 1.9 of the library has no ML-DSA or SLH-DSA
   mechanism, so `jarsigner` cannot sign with such a Cloud KMS key through it (M15).
8. **The release asset** `libkmsp11-1.9-linux-amd64.tar.gz` has the SHA-256 of T5 (GitHub's digest and a local
   download agree); it holds `libkmsp11.so`, its signature, the header and the licence.
9. **GitHub's OIDC token** carries `repository_id`, `environment`, `job_workflow_ref` and `ref` as standard claims.
10. **Pins** of T11 resolved through GitHub's API: `auth` v3.1.0 (2026-12-18) and `setup-opentofu` v2.0.2 are commits;
    OpenTofu 1.13.13 (2026-12-22) and the provider 8.12.0 are the latest releases.
11. **The basic role *Owner* can sign.** Google's documentation does not list the basic roles' permissions outside
    the console. The dataset of Google Cloud role definitions `iann0036/iam-dataset` (`gcp/role_permissions.json`,
    commit `dc664121c6`, 2026-12-14) lists `roles/owner` for `cloudkms.cryptoKeyVersions.useToSign`,
    `cloudkms.cryptoKeyVersions.viewPublicKey` and `cloudkms.keyRings.setIamPolicy`, and `roles/editor` for none of
    them. Cloud KMS's *IAM* page: "Only IAM principals with Owner (`roles/owner`) or Cloud KMS Admin
    (`roles/cloudkms.admin`) roles can grant or revoke access to Cloud KMS resources." Check 445 confirms it in the
    project.

Verified on 2026-12-25:

12. **`import` blocks in both tools.** Terraform's documentation of `import` (v1.10.x): `id` is "a literal string
    … or an expression that evaluates to a string, such as `var.instance_id`", known at plan time; the block is
    idempotent. OpenTofu's `CHANGELOG.md` of 1.6: "The `import` block `id` field now accepts an expression referencing
    other values …, as long as the value is a string known at plan time"; its documentation states the same
    idempotence. (OpenTofu's page of 1.10 still says "a literal string"; the changelog and the tool's behaviour
    since 1.6 decide.) The provider's import ids: `google_project_service` `{{project_id}}/{{service}}`,
    `google_storage_bucket` `{{project_id}}/{{bucket}}` or `{{bucket}}`.
13. **`gcloud storage buckets create`** (Google's reference) has `--location`, `--[no-]uniform-bucket-level-access`
    and `--[no-]public-access-prevention`, and no versioning flag; hence the first `apply` sets versioning.
14. **The bucket's `location`** is `ForceNew` in the provider and stored in upper case (`StateFunc` `ToUpper`), so
    `eu` and `EU` do not differ, and another location plans a replacement, which `prevent_destroy` refuses.
15. **CEL `matches` in attribute conditions is not documented.** Google's REST reference of
    `WorkloadIdentityPoolProvider.attributeCondition` says only "A Common Expression Language expression" and names
    the keywords `assertion`, `google` and `attribute`; its guides use `==`, `&&`, `in`, `startsWith` and `split`, never
    `matches`. The agent cannot call STS, so it cannot verify `matches`. The condition therefore uses
    `startsWith("refs/heads/diagnostic/")`, and R2.2 states exactly that; the environment's deployment branch pattern
    `diagnostic/*` admits only `diagnostic/‹topic›` (prepare-play M3).
16. **The bucket's import does not check the project.** In the provider's `resource_storage_bucket.go`
    (`resourceStorageBucketStateImporter`) the import id `‹project›/‹bucket›` is split and its project stored
    unchecked; the read fetches the bucket by name and sets `project_number` from the API's `projectNumber`. The
    data source `google_project` exports `number`. Hence the postcondition of §6.4.
17. **A deleted bucket's name** (Cloud Storage *About buckets*): "After you delete a bucket, anyone can reuse its
    name for a new bucket. The time it takes … is typically on the order of seconds"; a bucket of the same name
    created in another location within 10 minutes may answer 404 during that time. Hence *Starting again* (§6.4)
    deletes and recreates the bucket under the same name.

To verify by the maintainer at check 443: that the first `apply` in a new project imports the bucket and the two
APIs and passes with exactly the manual steps 1–3 of §6.4 (the agent cannot create a project).

To verify by the implementation: that `tofu validate` passes offline with a filesystem mirror of the provider
(registry.opentofu.org is not reachable from the agent's sandbox; GitHub's release of
`opentofu/terraform-provider-google` 8.12.0 is) and that the lock file created from that mirror is accepted by CI's
`-lockfile=readonly`, and that `terraform validate` (acceptance criterion 12) passes with the provider from
`releases.hashicorp.com` in a filesystem mirror. If any of these fails, the implementation stops and reports.

## 15. Security notes

- The credentials file (variant A: of `auth`, in the workspace; variant B: the action's, in `$RUNNER_TEMP/kmsp11/`)
  holds the URL and bearer token for GitHub's OIDC endpoint, valid for the job only; the post step deletes it; the
  job uploads only `signed/*.aab`.
- `libkmsp11` runs in the signing job, so its SHA-256 is part of the trusted code; a new release changes the
  constant in a reviewed pull request.
- In variant A, `auth` is code of another owner in the signing job (M19); it is pinned to a full commit SHA, and
  Dependabot's updates of it are reviewed like any change of the action. Variant B has no such action and more own
  code to review.

## 16. How each MUST is checked

| MUST | Static check (agent, acceptance criterion 13) | Check against the real system (maintainer, §13) |
|---|---|---|
| M1: the key is created in Cloud HSM and cannot be exported | `google_kms_crypto_key.upload` has `purpose = "ASYMMETRIC_SIGN"`, `version_template.protection_level = "HSM"`, no `import_only = true`, no `skip_initial_version_creation = true`; no `google_kms_key_ring_import_job` and no `google_kms_crypto_key_version` resource in `infra/play-signing/` | 444: protection level HSM, one version, no `importJob`, an attestation. Cloud KMS has no method that returns private key material (§1, §6.2); the check therefore proves "not exportable" by the HSM protection level and the generation inside the HSM |
| M3: of all GitHub jobs, only the environment's `sign` of `prepare-play-hsm.yml`, with approval, can sign | the provider's `attribute_condition` names `repository_id`, `environment == "google-play"`, `job_workflow_ref` with `prepare-play-hsm.yml@` and the two refs (§6.2); exactly one IAM binding of a KMS resource (`google_kms_key_ring_iam_member.signer`) for the `principalSet`; no `google_service_account`, no other `*_iam_member`, `*_iam_binding` or `*_iam_policy`; `sign` is the only job of `prepare-play-hsm.yml` with `environment:` and with `id-token: write` | 444 (only the `principalSet` is bound; the project grants roles only to the owner and service agents), 450 (the condition in the real provider; refused branch; the refusal of another workflow's token by reading the condition, or observed in 450's optional extra step), 446 and 448 (a run waits for approval) |
| M3, exception: the project's owner can sign (M33) | `TECHNICAL.md` *Signing with the Cloud HSM key* says so | 445 |
| M4: `sign` signs with the HSM key and references no keystore secret | `prepare-play-hsm.yml` contains no `secrets.`; neither it nor `sign-bundle-hsm` contains `PLAY_UPLOAD_KEYSTORE_BASE64`, `PLAY_UPLOAD_KEYSTORE_PASSWORD` or `PLAY_UPLOAD_KEY_ALIAS`; `sign-bundle-hsm` calls `jarsigner` only with `-storetype PKCS11`; the unit tests of §12.3 (the bundle's signer must equal the HSM key's certificate) | 448: `sign` signs, its summary says "the Cloud HSM key" and its SHA-256 equals the certificate of 446; 452: Play accepts the bundle |
| M9: the old workflow's files stay byte for byte unchanged | acceptance criterion 1 | — |
| M11: the state bucket is private, with uniform bucket-level access and object versioning; the bootstrap is solved; the fork's steps are documented | `google_storage_bucket.state` has `uniform_bucket_level_access = true`, `public_access_prevention = "enforced"`, `versioning { enabled = true }`; no `google_storage_bucket_iam_*`; `TECHNICAL.md` has the fork's steps (§9.1) | 443 |
| M32: the `import` blocks work in both OpenTofu and Terraform | acceptance criterion 12 (three `import` blocks, ids from variables; `tofu validate` and `terraform validate`); CI tests only OpenTofu (M10), so Terraform is checked locally | 443 (with the tool the maintainer uses; Terraform's import at apply time is covered only by §14 item 12) |
| M29: Cloud KMS data-access audit logs are on | `google_project_iam_audit_config.kms` for `cloudkms.googleapis.com` with `DATA_READ` and `DATA_WRITE` | 449: the audit config in the project's policy and the `AsymmetricSign` entries of 446 and 448 |

The agent can check only the static column; the MUSTs count as met when the checks of the right column pass after
the merge (acceptance criterion 11). A check of the right column that fails stops the switch-over at that check
(M31), and the maintainer decides how to go on.
