#!/usr/bin/env bash
# Decodes the optional dev signing keystore from $KEYSTORE_BASE64 into $RUNNER_TEMP and exports
# KELTKEY_DEV_KEYSTORE_FILE via $GITHUB_ENV. Without the secret (e.g. fork PRs) the run builds
# key-less, signed with the default Android debug key (fork-ready-builds M15).
set -euo pipefail
umask 077

if [ -z "${KEYSTORE_BASE64:-}" ]; then
  echo "::notice::KELTKEY_DEV_KEYSTORE_BASE64 is not set; this run builds key-less (fork-ready-builds M15)."
  exit 0
fi

keystore="$RUNNER_TEMP/keltkey-dev.jks"
printf '%s' "$KEYSTORE_BASE64" | base64 --decode > "$keystore"
echo "KELTKEY_DEV_KEYSTORE_FILE=$keystore" >> "$GITHUB_ENV"
echo "Dev keystore decoded."
