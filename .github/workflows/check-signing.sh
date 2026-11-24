#!/usr/bin/env bash
# Prints the debug APK's signing certificate to the job log and the job summary and checks it against the certificate lists
# of APPLICATION_ID (fork-ready-builds T15, M19; signed-build-policy M12, M13, design §7.2). The summary is written
# before the checks, so a failed run still shows the fingerprint (T13). A key-less APK has no certificate list and gets
# no list check (fork-ready-builds M8). Never prints a password or the developer variables' values.
#
# Inputs: ANDROID_HOME, BUILD_TOOLS_VERSION; optionally APPLICATION_ID, KELTKEY_DEV_KEYSTORE_FILE,
# KELTKEY_DEV_KEYSTORE_PASSWORD, KELTKEY_DEV_KEY_ALIAS, DEVELOPER_NAME, DEVELOPER_EMAIL, GITHUB_STEP_SUMMARY
# (default: standard output).
set -euo pipefail

summary="${GITHUB_STEP_SUMMARY:-/dev/stdout}"
debug_list="app/signing-certificates/${APPLICATION_ID:-}/debug.txt"
release_list="app/signing-certificates/${APPLICATION_ID:-}/release.txt"

# 1. The APK.
shopt -s nullglob
apks=(app/build/outputs/apk/debug/*.apk)
shopt -u nullglob
if [ "${#apks[@]}" -ne 1 ]; then
  echo "::error::Expected one APK in app/build/outputs/apk/debug, found ${#apks[@]}."
  exit 1
fi
apk="${apks[0]}"

# 2. Its certificate, in Play Console format.
apksigner="$ANDROID_HOME/build-tools/$BUILD_TOOLS_VERSION/apksigner"
if ! certs="$("$apksigner" verify --print-certs "$apk" 2>&1)"; then
  echo "::error::apksigner could not verify $apk:"
  echo "$certs"
  exit 1
fi
digests="$(printf '%s\n' "$certs" \
  | sed -nE 's/^(Signer #[0-9]+|V[0-9.]+ Signer:) certificate SHA-256 digest: ([0-9a-f]{64})$/\2/p' | sort -u)"
if [ -z "$digests" ] || [ "$(printf '%s\n' "$digests" | wc -l)" -ne 1 ]; then
  echo "::error::Expected one signing certificate in $apk."
  exit 1
fi
fingerprint="$(printf '%s' "$digests" | tr '[:lower:]' '[:upper:]' | sed -E 's/(..)/\1:/g; s/:$//')"

# 3. Which key signed it. Without a dev keystore, or with one whose alias is androiddebugkey, Gradle builds key-less
# (fork-ready-builds M8).
alias_lower="$(printf '%s' "${KELTKEY_DEV_KEY_ALIAS:-}" | tr '[:upper:]' '[:lower:]')"
if [ -n "${KELTKEY_DEV_KEYSTORE_FILE:-}" ] && [ -f "$KELTKEY_DEV_KEYSTORE_FILE" ] && [ "$alias_lower" != "androiddebugkey" ]; then
  if ! listing="$(keytool -list -v -keystore "$KELTKEY_DEV_KEYSTORE_FILE" -alias "${KELTKEY_DEV_KEY_ALIAS:-}" \
    -storepass:env KELTKEY_DEV_KEYSTORE_PASSWORD 2>&1)"; then
    echo "::error::keytool could not read the dev keystore."
    exit 1
  fi
  dev="$(printf '%s\n' "$listing" \
    | sed -nE 's/^[[:space:]]*SHA256: ([0-9A-F]{2}(:[0-9A-F]{2}){31})$/\1/p' | head -n 1)"
  if [ -z "$dev" ]; then
    echo "::error::keytool printed no SHA-256 fingerprint for the dev keystore."
    exit 1
  fi
  if [ "$dev" != "$fingerprint" ]; then
    echo "::error::The APK is not signed with the configured dev keystore."
    exit 1
  fi
  key="dev"
else
  key="key-less"
fi

# 4. The lists of APPLICATION_ID, with the line rule of the build (Gradle has validated their format, T2). A key-less
# build reads none.
read_list() {
  sed -E 's/^[[:space:]]+//; s/[[:space:]]+$//' "$1" | grep -vE '^(#|$)' || true
}
debug_entries=""
release_entries=""
if [ "$key" = "dev" ]; then
  debug_entries="$(read_list "$debug_list")"
  release_entries="$(read_list "$release_list")"
fi
on_list() {
  [ -n "$2" ] && printf '%s\n' "$2" | grep -qxF "$1"
}
release_count=0
if [ -n "$release_entries" ]; then release_count="$(printf '%s\n' "$release_entries" | wc -l | tr -d ' ')"; fi

# 5. The developer variables: unset or only whitespace counts as unset. Only their names are printed.
unset_names=()
for name in DEVELOPER_NAME DEVELOPER_EMAIL; do
  value="${!name:-}"
  if [ -z "${value//[[:space:]]/}" ]; then unset_names+=("$name"); fi
done
unset_list="$(IFS=,; echo "${unset_names[*]:-}")"
unset_list="${unset_list//,/, }"

# 6. The summary.
if [ "$key" = "dev" ]; then signed="dev keystore"
else signed="default debug key: a key-less build (fork-ready-builds M8), it has no certificate list"; fi
if [ "$key" != "dev" ]; then on_debug="—"
elif on_list "$fingerprint" "$debug_entries"; then on_debug="yes"; else on_debug="no"; fi
if [ "$key" != "dev" ]; then
  release="—"
elif [ "$release_count" -eq 0 ]; then
  release="empty: release builds show the stub until the Play app signing fingerprints are added (TECHNICAL.md, *Release procedure*)"
else
  release="$release_count fingerprints"
fi
if [ "${#unset_names[@]}" -eq 0 ]; then developer="both set"; else developer="not set: $unset_list"; fi
{
  echo "### Signing certificate of the debug APK"
  echo "| | |"
  echo "|---|---|"
  echo "| SHA-256 (Play Console format) | \`$fingerprint\` |"
  echo "| Signed with | $signed |"
  echo "| On the debug list | $on_debug |"
  echo "| Release list | $release |"
  echo "| Developer variables | $developer |"
} >> "$summary"
echo "Signing certificate SHA-256 (Play Console format): $fingerprint; signed with: $signed"

# 7. The checks, all evaluated before the exit.
failed=0
if [ "$key" = "dev" ]; then
  if [ "$on_debug" = "no" ]; then
    echo "::error::The dev keystore's certificate is not on $debug_list; add the fingerprint from the job log or summary."
    failed=1
  fi
  if on_list "$fingerprint" "$release_entries"; then
    echo "::error::The dev keystore's certificate is on $release_list; remove it."
    failed=1
  fi
  if [ "${#unset_names[@]}" -gt 0 ]; then
    echo "::warning::The APK is signed with the dev keystore, but $unset_list is not set; its privacy policy names no developer."
  fi
  if [ "$release_count" -eq 0 ]; then
    echo "::notice::The release list is empty; release builds show the stub."
  fi
else
  echo "::notice::Key-less build; the APK shows the privacy policy stub."
fi
exit "$failed"
