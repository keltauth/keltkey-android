# Inputs (cloud-hsm-signing M6, T8). Values go into a local, uncommitted terraform.tfvars; see
# terraform.tfvars.example.
variable "project_id" {
  type        = string
  description = "The Google Cloud project that holds the key, the pool and the state bucket."

  validation {
    condition     = can(regex("^[a-z][a-z0-9-]{4,28}[a-z0-9]$", var.project_id))
    error_message = "project_id must be a Google Cloud project id: 6 to 30 lower-case letters, digits and hyphens, starting with a letter."
  }
}

variable "location" {
  type        = string
  description = "The location of the key ring, for example europe."

  validation {
    condition     = var.location != "" && can(regex("^[a-z0-9-]+$", var.location))
    error_message = "location must be non-empty lower-case letters, digits and hyphens, for example europe."
  }
}

variable "state_bucket" {
  type        = string
  description = "The name of the Cloud Storage bucket for the state; globally unique, for example <project_id>-tfstate."

  validation {
    condition     = can(regex("^[a-z0-9][a-z0-9_-]{1,61}[a-z0-9]$", var.state_bucket))
    error_message = "state_bucket must be a Cloud Storage bucket name: 3 to 63 lower-case letters, digits, hyphens and underscores."
  }
}

variable "state_bucket_location" {
  type        = string
  description = "The location of the state bucket, for example EU. It cannot be changed afterwards."

  validation {
    condition     = var.state_bucket_location != ""
    error_message = "state_bucket_location must not be empty, for example EU."
  }
}

variable "github_repository" {
  type        = string
  description = "owner/name exactly as gh api repos/<owner>/<name> --jq .full_name prints it; the condition compares it case-sensitively."

  validation {
    condition     = can(regex("^[A-Za-z0-9-]+/[A-Za-z0-9._-]+$", var.github_repository))
    error_message = "github_repository must be owner/name, exactly as gh api repos/<owner>/<name> --jq .full_name prints it."
  }
}

variable "github_repository_id" {
  type        = string
  description = "The repository's numeric id (gh api repos/<owner>/<name> --jq .id)."

  validation {
    condition     = can(regex("^[0-9]+$", var.github_repository_id))
    error_message = "github_repository_id must be digits only (gh api repos/<owner>/<name> --jq .id)."
  }
}

variable "key_ring" {
  type        = string
  default     = "play-signing"
  description = "The name of the key ring."

  validation {
    condition     = can(regex("^[A-Za-z0-9_-]{1,63}$", var.key_ring))
    error_message = "key_ring must be 1 to 63 letters, digits, underscores and hyphens."
  }
}

variable "key" {
  type        = string
  default     = "upload"
  description = "The name of the signing key."

  validation {
    condition     = can(regex("^[A-Za-z0-9_-]{1,63}$", var.key))
    error_message = "key must be 1 to 63 letters, digits, underscores and hyphens."
  }
}

variable "pool_id" {
  type        = string
  default     = "github"
  description = "The id of the workload identity pool."

  validation {
    condition     = can(regex("^[a-z0-9-]{4,32}$", var.pool_id))
    error_message = "pool_id must be 4 to 32 lower-case letters, digits and hyphens."
  }
}

variable "provider_id" {
  type        = string
  default     = "github-actions"
  description = "The id of the workload identity pool provider."

  validation {
    condition     = can(regex("^[a-z0-9-]{4,32}$", var.provider_id))
    error_message = "provider_id must be 4 to 32 lower-case letters, digits and hyphens."
  }
}
