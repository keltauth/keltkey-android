#!/usr/bin/env bash
# Decodes the optional dev signing keystore from $KEYSTORE_BASE64 into $RUNNER_TEMP and exports
# KELTKEY_DEV_KEYSTORE_FILE via $GITHUB_ENV. Without the secret (e.g. fork PRs) the build uses
# the default Android debug key.
set -euo pipefail
umask 077

if [ -z "${KEYSTORE_BASE64:-}" ]; then
  echo "::notice::KELTKEY_DEV_KEYSTORE_BASE64 is not set; the debug APK is signed with the default debug key."
  exit 0
fi

keystore="$RUNNER_TEMP/keltkey-dev.jks"
printf '%s' "$KEYSTORE_BASE64" | base64 --decode > "$keystore"
echo "KELTKEY_DEV_KEYSTORE_FILE=$keystore" >> "$GITHUB_ENV"
echo "Dev keystore decoded."
