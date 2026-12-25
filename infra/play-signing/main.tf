# The Cloud HSM signing key and the trust path from GitHub's environment to it (cloud-hsm-signing M1, M3, M11,
# M15, M29, T8-T11). No service account and no IAM resource besides the role binding on the key ring and the audit
# configuration.

locals {
  services = toset([
    "serviceusage.googleapis.com",
    "cloudresourcemanager.googleapis.com",
    "cloudkms.googleapis.com",
    "iam.googleapis.com",
    "sts.googleapis.com",
    "storage.googleapis.com",
  ])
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

resource "google_iam_workload_identity_pool" "github" {
  workload_identity_pool_id = var.pool_id

  depends_on = [google_project_service.api]
}

# The condition names the workflow file; the cleanup that renames it changes this condition (M3).
resource "google_iam_workload_identity_pool_provider" "github" {
  workload_identity_pool_id          = google_iam_workload_identity_pool.github.workload_identity_pool_id
  workload_identity_pool_provider_id = var.provider_id

  attribute_mapping = {
    "google.subject"             = "assertion.sub"
    "attribute.repository_id"    = "assertion.repository_id"
    "attribute.environment"      = "assertion.environment"
    "attribute.job_workflow_ref" = "assertion.job_workflow_ref"
    "attribute.ref"              = "assertion.ref"
  }

  attribute_condition = format(
    "assertion.repository_id == \"%s\" && assertion.environment == \"google-play\" && assertion.job_workflow_ref == \"%s/.github/workflows/prepare-play-hsm.yml@\" + assertion.ref && (assertion.ref == \"refs/heads/main\" || assertion.ref.startsWith(\"refs/heads/diagnostic/\"))",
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

resource "google_kms_key_ring_iam_member" "signer" {
  key_ring_id = google_kms_key_ring.ring.id
  role        = google_project_iam_custom_role.signer.id
  member      = "principalSet://iam.googleapis.com/${google_iam_workload_identity_pool.github.name}/attribute.repository_id/${var.github_repository_id}"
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
