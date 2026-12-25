# What the bootstrap creates by hand is imported at the first apply (cloud-hsm-signing M32, T9). The ids are built
# only from variables, so both OpenTofu and Terraform know them at plan time. An import block is idempotent: once
# the resource is in the state, it plans no further import.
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
