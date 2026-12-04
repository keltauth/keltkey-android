#!/usr/bin/env bash
# Checks that this repository's GitHub Actions configuration is complete before anything is built
# (fork-ready-builds M14; post-build-signing T16). Runs on every push and manual run, and on a pull request run with
# APPLICATION_ID set (post-build-signing T13). The signing jobs check the signing secrets (post-build-signing M16).
# Never prints a value, only the names of the missing ones.
#
# Inputs: APPLICATION_ID, DEVELOPER_NAME, DEVELOPER_EMAIL (variables).
set -euo pipefail

missing=()
for name in APPLICATION_ID DEVELOPER_NAME DEVELOPER_EMAIL; do
  value="${!name:-}"
  if [ -z "${value//[[:space:]]/}" ]; then missing+=("$name"); fi
done

if [ "${#missing[@]}" -gt 0 ]; then
  names="$(IFS=,; echo "${missing[*]}")"
  echo "::error::Missing repository configuration: ${names//,/, }. See FORKING.md."
  exit 1
fi
echo "Repository configuration complete."
