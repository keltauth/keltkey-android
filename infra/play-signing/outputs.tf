# The values that TECHNICAL.md maps to the repository variables PLAY_UPLOAD_HSM_* and PLAY_SIGNING_* (cloud-hsm-signing T8;
# cloud-hsm-cleanup M4; check-play-signing T2; play-signing-organisation M29).
output "workload_identity_provider" {
  description = "The signing provider's full name."
  value       = google_iam_workload_identity_pool_provider.signing.name
}

output "check_workload_identity_provider" {
  description = "The check provider's full name."
  value       = google_iam_workload_identity_pool_provider.check.name
}

output "key_ring" {
  description = "The key ring's id."
  value       = google_kms_key_ring.ring.id
}

output "key" {
  description = "The signing key's name."
  value       = var.key
}

output "state_bucket" {
  description = "The state bucket's name."
  value       = google_storage_bucket.state.name
}

output "reviewer_service_account" {
  description = "The reviewer's service account."
  value       = google_service_account.reviewer.email
}

output "organization_domain" {
  description = "The organisation's domain; the repository variable PLAY_SIGNING_ORGANIZATION_DOMAIN of check-play-signing."
  value       = var.organization_domain
}

output "org_log_sink_writer" {
  description = "The writer identity of the organisation's log sink, or empty; the repository variable PLAY_SIGNING_ORG_LOG_SINK_WRITER of check-play-signing."
  value       = var.org_log_sink_writer
}
