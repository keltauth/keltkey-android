# The state lies in the bucket from the first apply on; its name is given at init
# (-backend-config=bucket=<state_bucket>), so a fork needs no code change (cloud-hsm-signing M11, M32, T9).
# There is no override file and no local state.
terraform {
  backend "gcs" {
    prefix = "play-signing"
  }
}
