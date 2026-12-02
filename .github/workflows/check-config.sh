#!/usr/bin/env bash
# Checks that this repository's GitHub Actions configuration is complete before anything is built
# (fork-ready-builds M14, T14). Runs on every push and manual run, and on a pull request run that has the keystore
# secret (dependency-verification M17, T10).
# Never prints a value, only the names of the missing ones.
#
# Inputs: KELTKEY_DEV_KEYSTORE_BASE64, KELTKEY_DEV_KEYSTORE_PASSWORD, KELTKEY_DEV_KEY_ALIAS, KELTKEY_DEV_KEY_PASSWORD
# (secrets), APPLICATION_ID, DEVELOPER_NAME, DEVELOPER_EMAIL (variables).
set -euo pipefail

missing=()
for name in KELTKEY_DEV_KEYSTORE_BASE64 KELTKEY_DEV_KEYSTORE_PASSWORD KELTKEY_DEV_KEY_ALIAS KELTKEY_DEV_KEY_PASSWORD \
  APPLICATION_ID DEVELOPER_NAME DEVELOPER_EMAIL; do
  value="${!name:-}"
  if [ -z "${value//[[:space:]]/}" ]; then missing+=("$name"); fi
done

if [ "${#missing[@]}" -gt 0 ]; then
  names="$(IFS=,; echo "${missing[*]}")"
  echo "::error::Missing repository configuration: ${names//,/, }. See FORKING.md."
  exit 1
fi
echo "Repository configuration complete."
