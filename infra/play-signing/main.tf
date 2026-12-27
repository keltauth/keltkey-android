# The Cloud HSM signing key and the trust path from GitHub's environment play-signing to it (check-play-signing M7;
# cloud-hsm-signing M1, M3, M11, M15, M29, T8-T11). Two workload identity pools and no service account: the signing
# pool, whose principal alone has the signing role on the key ring, and the check pool, whose principal alone has
# the read-only role on the project.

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
# only when the plan or an assertion of the check needs it.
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
    "iam.roles.get",
    "iam.workloadIdentityPools.get",
    "iam.workloadIdentityPools.getAttestationRules",
    "iam.workloadIdentityPoolProviders.get",
    "iam.workloadIdentityPoolProviders.list",
    "iam.serviceAccounts.list",
  ]

  depends_on = [google_project_service.api]
}

resource "google_project_iam_member" "checker" {
  project = var.project_id
  role    = google_project_iam_custom_role.checker.id
  member  = "principalSet://iam.googleapis.com/${google_iam_workload_identity_pool.check.name}/attribute.repository_id/${var.github_repository_id}"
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
