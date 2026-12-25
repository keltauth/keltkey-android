# Tool and provider versions (cloud-hsm-signing M10, T10). Both OpenTofu and Terraform are 1.x; the import blocks
# with variable ids of imports.tf need 1.6 or later.
terraform {
  required_version = ">= 1.10.0"

  required_providers {
    google = {
      source  = "hashicorp/google"
      version = "~> 8.12"
    }
  }
}
