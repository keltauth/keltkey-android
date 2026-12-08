#!/usr/bin/env bash
# Signs the release build of build-fakerelease with a throwaway key (build-apk-inputs M1, T3). The key is created
# here, used for this one APK and deleted on exit; it is no secret and is never stored. Gradle writes the APK as
# app-release-unsigned.apk, already aligned for 16 KB pages, so it needs no zipalign (design F1).
#
# Inputs: APPLICATION_ID (the suffixed app id, ‹id›.fakerelease), BUILD_TOOLS_VERSION, ANDROID_HOME, RUNNER_TEMP,
# GITHUB_STEP_SUMMARY. Output: signed/‹APPLICATION_ID›-nolog.apk.
set -euo pipefail

apksigner="$ANDROID_HOME/build-tools/$BUILD_TOOLS_VERSION/apksigner"
shopt -s nullglob
unsigned=(app/build/outputs/apk/release/*-unsigned.apk)
if [ "${#unsigned[@]}" -ne 1 ]; then
  echo "::error::Expected one unsigned release APK in app/build/outputs/apk/release/, found ${#unsigned[@]}."
  exit 1
fi

keys="$(mktemp -d "$RUNNER_TEMP/fakerelease.XXXXXX")"
trap 'rm -rf "$keys"' EXIT
head -c 32 /dev/urandom | base64 > "$keys/password"
keytool -genkeypair -keystore "$keys/throwaway.p12" -storetype PKCS12 -storepass:file "$keys/password" \
  -alias throwaway -keyalg RSA -keysize 3072 -validity 30 -dname "CN=$APPLICATION_ID throwaway key" 2> /dev/null

mkdir -p signed
signed="signed/$APPLICATION_ID-nolog.apk"
# No v4 signature, so apksigner writes no .idsig file next to the APK.
"$apksigner" sign --ks "$keys/throwaway.p12" --ks-key-alias throwaway --ks-pass "file:$keys/password" \
  --v4-signing-enabled false --out "$signed" "${unsigned[0]}"

# The digest lines as docs/scripts/sign-dev-apk.sh reads them; one per signer and scheme.
certs="$("$apksigner" verify --print-certs "$signed")"
mapfile -t digests < <(sed -nE 's/^(Signer #[0-9]+|V[0-9.]+ Signer:) certificate SHA-256 digest: ([0-9a-f]{64})$/\2/p' \
  <<< "$certs" | sort -u)
if [ "${#digests[@]}" -ne 1 ]; then
  echo "::error::$signed has ${#digests[@]} signers, expected one."
  exit 1
fi
fingerprint="$(tr '[:lower:]' '[:upper:]' <<< "${digests[0]}" | sed 's/../&:/g; s/:$//')"

echo "Throwaway signing certificate SHA-256 (Play Console format): $fingerprint"
{
  echo "### $APPLICATION_ID, signed with a throwaway key"
  echo
  echo "Certificate SHA-256: \`$fingerprint\`"
} >> "$GITHUB_STEP_SUMMARY"
