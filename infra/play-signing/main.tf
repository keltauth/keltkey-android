# The Cloud HSM signing key and the trust path from GitHub's environment play-signing to it (check-play-signing M7;
# cloud-hsm-signing M1, M3, M11, M15, M29, T8-T11), the reviewer's read-only account and the alerts
# (play-signing-organisation M8-M11, M14, M15, M18, M23). Two workload identity pools: the signing pool, whose
# principal alone has the signing role on the key ring, and the check pool, whose principal set can only impersonate
# the check's service account. Two service accounts, the reviewer's and the check's, both without a key.

locals {
  services = toset([
    "serviceusage.googleapis.com",
    "cloudresourcemanager.googleapis.com",
    "cloudkms.googleapis.com",
    "iam.googleapis.com",
    "sts.googleapis.com",
    "storage.googleapis.com",
    "monitoring.googleapis.com",
    "logging.googleapis.com",
    "iamcredentials.googleapis.com",
    "cloudbilling.googleapis.com",
    "orgpolicy.googleapis.com",
  ])

  reviewer_roles = [
    "roles/iam.securityReviewer",
    "roles/cloudkms.viewer",
    "roles/logging.privateLogViewer",
    "roles/monitoring.viewer",
  ]

  # The signing pool's principals, as an anchored regular expression with the dots escaped for the Logging query
  # language (play-signing-organisation M14).
  signing_principal_regex = "^${replace("principal://iam.googleapis.com/projects/${data.google_project.this.number}/locations/global/workloadIdentityPools/${var.pool_id}/", ".", "\\.")}"
}

resource "google_project_service" "api" {
  for_each = local.services

  service            = each.key
  disable_on_destroy = false
}

# The provider's project, for its number in the bucket's postcondition. No depends_on: the API it calls is turned on
# by the bootstrap, so the postcondition is checked in the first plan.
data "google_project" "this" {}

resource "google_storage_bucket" "state" {
  name                        = var.state_bucket
  location                    = var.state_bucket_location
  uniform_bucket_level_access = true
  public_access_prevention    = "enforced"
  force_destroy               = false

  versioning {
    enabled = true
  }

  lifecycle_rule {
    condition {
      num_newer_versions = 10
    }
    action {
      type = "Delete"
    }
  }

  lifecycle {
    prevent_destroy = true

    postcondition {
      condition     = tostring(self.project_number) == data.google_project.this.number
      error_message = "The state bucket is not in the project var.project_id; create it there (TECHNICAL.md, Signing with the Cloud HSM key)."
    }
  }

  depends_on = [google_project_service.api]
}

resource "google_kms_key_ring" "ring" {
  name     = var.key_ring
  location = var.location

  depends_on = [google_project_service.api]
}

# An HSM key is generated inside the HSM and never leaves it (M1). No rotation: asymmetric keys do not rotate.
resource "google_kms_crypto_key" "upload" {
  name                       = var.key
  key_ring                   = google_kms_key_ring.ring.id
  purpose                    = "ASYMMETRIC_SIGN"
  destroy_scheduled_duration = "2592000s"

  version_template {
    algorithm        = "RSA_SIGN_PKCS1_4096_SHA256"
    protection_level = "HSM"
  }

  lifecycle {
    prevent_destroy = true
  }

  depends_on = [google_project_service.api]
}

resource "google_iam_workload_identity_pool" "signing" {
  workload_identity_pool_id = var.pool_id

  depends_on = [google_project_service.api]
}

# The condition names the workflow file; the cleanup that renames it changes this condition (M3).
resource "google_iam_workload_identity_pool_provider" "signing" {
  workload_identity_pool_id          = google_iam_workload_identity_pool.signing.workload_identity_pool_id
  workload_identity_pool_provider_id = var.provider_id

  attribute_mapping = {
    "google.subject"             = "assertion.sub"
    "attribute.repository_id"    = "assertion.repository_id"
    "attribute.environment"      = "assertion.environment"
    "attribute.job_workflow_ref" = "assertion.job_workflow_ref"
    "attribute.ref"              = "assertion.ref"
  }

  attribute_condition = format(
    "assertion.repository_id == \"%s\" && assertion.environment == \"play-signing\" && assertion.job_workflow_ref == \"%s/.github/workflows/prepare-play-hsm.yml@\" + assertion.ref && (assertion.ref == \"refs/heads/main\" || assertion.ref.startsWith(\"refs/heads/diagnostic/\"))",
    var.github_repository_id,
    var.github_repository,
  )

  oidc {
    issuer_uri = "https://token.actions.githubusercontent.com"
  }
}

# The minimum libkmsp11 needs (its user guide, Authentication and Authorization).
resource "google_project_iam_custom_role" "signer" {
  role_id = "playUploadSigner"
  title   = "Play upload signer"
  permissions = [
    "cloudkms.cryptoKeys.list",
    "cloudkms.cryptoKeyVersions.list",
    "cloudkms.cryptoKeyVersions.viewPublicKey",
    "cloudkms.cryptoKeyVersions.useToSign",
  ]

  depends_on = [google_project_service.api]
}

resource "google_kms_key_ring_iam_member" "signing" {
  key_ring_id = google_kms_key_ring.ring.id
  role        = google_project_iam_custom_role.signer.id
  member      = "principalSet://iam.googleapis.com/${google_iam_workload_identity_pool.signing.name}/attribute.repository_id/${var.github_repository_id}"
}

# The pool of the workflow check-play-signing, apart from the signing pool: the signing role is bound to a principal
# set of the signing pool, so no token of this pool can fall under it.
resource "google_iam_workload_identity_pool" "check" {
  workload_identity_pool_id = var.check_pool_id

  lifecycle {
    precondition {
      condition     = var.check_pool_id != var.pool_id
      error_message = "check_pool_id must differ from pool_id."
    }
  }

  depends_on = [google_project_service.api]
}

# No environment: the token's job_workflow_ref names the workflow file and the ref, so only check-play-signing.yml on
# main gets a token (check-play-signing M7).
resource "google_iam_workload_identity_pool_provider" "check" {
  workload_identity_pool_id          = google_iam_workload_identity_pool.check.workload_identity_pool_id
  workload_identity_pool_provider_id = var.check_provider_id

  attribute_mapping = {
    "google.subject"             = "assertion.sub"
    "attribute.repository_id"    = "assertion.repository_id"
    "attribute.job_workflow_ref" = "assertion.job_workflow_ref"
  }

  attribute_condition = format(
    "assertion.repository_id == \"%s\" && assertion.job_workflow_ref == \"%s/.github/workflows/check-play-signing.yml@refs/heads/main\"",
    var.github_repository_id,
    var.github_repository,
  )

  oidc {
    issuer_uri = "https://token.actions.githubusercontent.com"
  }
}

# Only read permissions: never useToSign, never a write permission (check-play-signing M3). A permission is added
# only when the plan or an assertion of the check needs it. The reviewer's account and the alerts add the reads their
# plan and rows need (play-signing-organisation M19).
resource "google_project_iam_custom_role" "checker" {
  role_id = "playSigningChecker"
  title   = "Play signing checker"
  permissions = [
    "resourcemanager.projects.get",
    "resourcemanager.projects.getIamPolicy",
    "serviceusage.services.get",
    "serviceusage.services.list",
    "storage.buckets.get",
    "storage.objects.get",
    "storage.objects.list",
    "cloudkms.keyRings.get",
    "cloudkms.keyRings.getIamPolicy",
    "cloudkms.cryptoKeys.get",
    "cloudkms.cryptoKeys.list",
    "cloudkms.cryptoKeys.getIamPolicy",
    "cloudkms.cryptoKeyVersions.list",
    "logging.buckets.get",
    "logging.sinks.get",
    "iam.roles.get",
    "iam.workloadIdentityPools.get",
    "iam.workloadIdentityPools.getAttestationRules",
    "iam.workloadIdentityPoolProviders.get",
    "iam.workloadIdentityPoolProviders.list",
    "iam.serviceAccounts.list",
    "monitoring.alertPolicies.get",
    "monitoring.notificationChannels.get",
    "iam.serviceAccounts.get",
    "iam.serviceAccounts.getIamPolicy",
    "iam.serviceAccountKeys.list",
  ]

  depends_on = [google_project_service.api]
}

resource "google_project_iam_member" "checker" {
  project = var.project_id
  role    = google_project_iam_custom_role.checker.id
  member  = "serviceAccount:${google_service_account.checker.email}"
}

# Data-access audit logs of Cloud KMS (M29).
resource "google_project_iam_audit_config" "kms" {
  project = var.project_id
  service = "cloudkms.googleapis.com"

  audit_log_config {
    log_type = "DATA_READ"
  }

  audit_log_config {
    log_type = "DATA_WRITE"
  }

  depends_on = [google_project_service.api]
}

# The data-access entries of the key `upload` keep 400 days in a log bucket of their own; `_Default` keeps its own copies
# for 30 days, so the alerts A and B are unchanged. Step 1 of TECHNICAL.md creates the bucket unlocked; step 2 sets
# locked = true, which cannot be undone: the retention can then never change and the bucket cannot be deleted.
resource "google_logging_project_bucket_config" "signatures" {
  project        = var.project_id
  location       = "global"
  bucket_id      = "upload-signatures"
  retention_days = 400
  description    = "Cloud KMS data-access entries of the key upload"
  locked         = false

  lifecycle {
    prevent_destroy = true
  }

  depends_on = [google_project_service.api]
}

resource "google_logging_project_sink" "signatures" {
  name                   = "upload-signatures"
  destination            = "logging.googleapis.com/${google_logging_project_bucket_config.signatures.id}"
  filter                 = "log_id(\"cloudaudit.googleapis.com/data_access\") AND protoPayload.serviceName=\"cloudkms.googleapis.com\" AND protoPayload.resourceName=~\"^${google_kms_crypto_key.upload.id}(/|$)\""
  unique_writer_identity = true
}

# The sink's own writer identity may route entries and write to log buckets of the project.
resource "google_project_iam_member" "sink_writer" {
  for_each = toset(["roles/logging.logWriter", "roles/logging.bucketWriter"])

  project = var.project_id
  role    = each.key
  member  = google_logging_project_sink.signatures.writer_identity
}

# The reviewer reads the setup with access tokens that a token creator makes by impersonation (one hour); the account
# has no key, and the organisation's policies refuse one (play-signing-organisation M8, M9, M26).
resource "google_service_account" "reviewer" {
  account_id   = "play-signing-reviewer"
  display_name = "Play signing reviewer"
  description  = "Read-only access for a reviewer. No key; tokens by impersonation only."

  depends_on = [google_project_service.api]
}

# Authoritative: any other member or role on the account is drift. The members are lowered, so their case in
# terraform.tfvars does not matter (play-signing-organisation M10, M28).
data "google_iam_policy" "reviewer" {
  binding {
    role    = "roles/iam.serviceAccountTokenCreator"
    members = sort([for m in var.reviewer_token_creators : lower(m)])
  }
}

resource "google_service_account_iam_policy" "reviewer" {
  service_account_id = google_service_account.reviewer.name
  policy_data        = data.google_iam_policy.reviewer.policy_data
}

resource "google_project_iam_member" "reviewer" {
  for_each = toset(local.reviewer_roles)

  project = var.project_id
  role    = each.key
  member  = "serviceAccount:${google_service_account.reviewer.email}"
}

# The check reads as this account: the check pool's principal set can impersonate it and nothing else. The account has
# no key, and the organisation's policies refuse one (check-organisation-reads M12).
resource "google_service_account" "checker" {
  account_id   = "play-signing-checker"
  display_name = "Play signing checker"
  description  = "Read-only access for check-play-signing. No key; tokens by impersonation from the pool github-check only."

  depends_on = [google_project_service.api]
}

# Authoritative: any other member or role on the account is drift.
data "google_iam_policy" "checker" {
  binding {
    role    = "roles/iam.workloadIdentityUser"
    members = ["principalSet://iam.googleapis.com/${google_iam_workload_identity_pool.check.name}/attribute.repository_id/${var.github_repository_id}"]
  }
}

resource "google_service_account_iam_policy" "checker" {
  service_account_id = google_service_account.checker.name
  policy_data        = data.google_iam_policy.checker.policy_data
}

# The address is used here and nowhere else (play-signing-organisation M23, M24).
resource "google_monitoring_notification_channel" "email" {
  type         = "email"
  display_name = "Play signing alerts"

  labels = {
    email_address = var.alert_email
  }

  depends_on = [google_project_service.api]
}

# A: the signing workflow's signatures (play-signing-organisation M15).
resource "google_monitoring_alert_policy" "sign_workflow" {
  display_name = "Play upload key used by the signing workflow"
  combiner     = "OR"

  conditions {
    display_name = "AsymmetricSign by the signing pool"

    condition_matched_log {
      filter = "log_id(\"cloudaudit.googleapis.com/data_access\") AND protoPayload.serviceName=\"cloudkms.googleapis.com\" AND protoPayload.methodName=\"AsymmetricSign\" AND protoPayload.authenticationInfo.principalSubject=~\"${local.signing_principal_regex}\""

      label_extractors = {
        principal = "EXTRACT(protoPayload.authenticationInfo.principalSubject)"
        email     = "EXTRACT(protoPayload.authenticationInfo.principalEmail)"
      }
    }
  }

  alert_strategy {
    notification_rate_limit {
      period = "300s"
    }
    auto_close = "1800s"
  }

  documentation {
    content   = "A key of the Play signing project signed through the signing workflow's pool: a release or certificate run of prepare-play-hsm. If you did not approve such a run, check the runs of prepare-play-hsm and the environment play-signing."
    mime_type = "text/markdown"
  }

  notification_channels = [google_monitoring_notification_channel.email.id]
}

# B: every signature, and every refused attempt, by another principal (play-signing-organisation M14, T20).
resource "google_monitoring_alert_policy" "sign_other" {
  display_name = "Play upload key used outside the signing workflow"
  severity     = "CRITICAL"
  combiner     = "OR"

  conditions {
    display_name = "AsymmetricSign by another principal"

    condition_matched_log {
      filter = "log_id(\"cloudaudit.googleapis.com/data_access\") AND protoPayload.serviceName=\"cloudkms.googleapis.com\" AND protoPayload.methodName=\"AsymmetricSign\" AND NOT protoPayload.authenticationInfo.principalSubject=~\"${local.signing_principal_regex}\""

      label_extractors = {
        principal = "EXTRACT(protoPayload.authenticationInfo.principalSubject)"
        email     = "EXTRACT(protoPayload.authenticationInfo.principalEmail)"
      }
    }
  }

  alert_strategy {
    notification_rate_limit {
      period = "300s"
    }
    auto_close = "1800s"
  }

  documentation {
    content   = "A key of the Play signing project signed, or was asked to sign, for a principal outside the signing workflow's pool. Open the entry in the Logs Explorer and read protoPayload.status. A status code other than 0, for example 7 (PERMISSION_DENIED), means that the request was refused and nothing was signed: check who tried, and the project's IAM policy and the organisation's. Without a status code, or with 0, the key signed: unless you signed yourself, treat it as a misuse of the upload key, check the project's IAM policy and the organisation's and the audit log, and request an upload key reset in Play Console."
    mime_type = "text/markdown"
  }

  notification_channels = [google_monitoring_notification_channel.email.id]
}

# C: every Admin Activity entry of the project (play-signing-organisation M14, M38, M39).
resource "google_monitoring_alert_policy" "change" {
  display_name = "Change in the Play signing project"
  severity     = "WARNING"
  combiner     = "OR"

  conditions {
    display_name = "Admin Activity audit log entry"

    condition_matched_log {
      filter = "log_id(\"cloudaudit.googleapis.com/activity\")"

      label_extractors = {
        principal = "EXTRACT(protoPayload.authenticationInfo.principalEmail)"
        method    = "EXTRACT(protoPayload.methodName)"
      }
    }
  }

  alert_strategy {
    notification_rate_limit {
      period = "300s"
    }
    auto_close = "1800s"
  }

  documentation {
    content   = "The Admin Activity audit log of the Play signing project has a new entry: a change of IAM, the audit configuration, a pool or provider, a role, a key, a service account, an alert, a log sink or the project. If it is not your apply or your step, check the entry in the Logs Explorer."
    mime_type = "text/markdown"
  }

  notification_channels = [google_monitoring_notification_channel.email.id]
}
