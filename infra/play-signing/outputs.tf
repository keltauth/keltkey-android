# The values that TECHNICAL.md maps to the repository variables PLAY_UPLOAD_HSM_* (cloud-hsm-signing T8; cloud-hsm-cleanup M4).
output "workload_identity_provider" {
  description = "The provider's full name."
  value       = google_iam_workload_identity_pool_provider.github.name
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
