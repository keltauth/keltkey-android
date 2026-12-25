# Every resource lies in the project var.project_id, so none has its own project argument (cloud-hsm-signing M12).
provider "google" {
  project = var.project_id
}
