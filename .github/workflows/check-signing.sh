#!/usr/bin/env bash
# Prints the dev APK's signing certificate to the job log and the job summary (the summary also shows its CN) and checks
# it against the certificate lists of APPLICATION_ID (fork-ready-builds T15, M19; signed-build-policy M12, M13, design
# §7.2). The summary is written before the checks, so a failed run still shows the fingerprint (T13). A key-less APK has
# no certificate list and gets no list check (fork-ready-builds M8). Never prints a password or the developer variables'
# values.
#
# Inputs: ANDROID_HOME, BUILD_TOOLS_VERSION; optionally HAS_DEV_KEY (the job's key flag: true when the run has the
# keystore secret, dependency-verification M17, T11), APPLICATION_ID, KELTKEY_DEV_KEYSTORE_FILE,
# KELTKEY_DEV_KEYSTORE_PASSWORD, KELTKEY_DEV_KEY_ALIAS, DEVELOPER_NAME, DEVELOPER_EMAIL, GITHUB_STEP_SUMMARY
# (default: standard output).
set -euo pipefail

# A run with the keystore secret must have decoded it (dependency-verification T11). Any other value of HAS_DEV_KEY
# is the key-less path, which reads no keystore.
has_dev_key="${HAS_DEV_KEY:-}"
if [ "$has_dev_key" = "true" ] && { [ -z "${KELTKEY_DEV_KEYSTORE_FILE:-}" ] || [ ! -f "$KELTKEY_DEV_KEYSTORE_FILE" ]; }; then
  echo "::error::This run has the keystore secret, but the dev keystore was not decoded."
  exit 1
fi

summary="${GITHUB_STEP_SUMMARY:-/dev/stdout}"
debug_list="app/signing-certificates/${APPLICATION_ID:-}/debug.txt"
release_list="app/signing-certificates/${APPLICATION_ID:-}/release.txt"

# 1. The APK.
shopt -s nullglob
apks=(app/build/outputs/apk/dev/*.apk)
shopt -u nullglob
if [ "${#apks[@]}" -ne 1 ]; then
  echo "::error::Expected one APK in app/build/outputs/apk/dev, found ${#apks[@]}."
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
dns="$(printf '%s\n' "$certs" \
  | sed -nE 's/^(Signer #[0-9]+|V[0-9.]+ Signer:) certificate DN: (.*)$/\2/p' | sort -u)"
if [ -z "$dns" ] || [ "$(printf '%s\n' "$dns" | wc -l)" -ne 1 ]; then
  echo "::error::Expected one signing certificate DN in $apk."
  exit 1
fi

# The CN values of the DN, one per line, in the order apksigner prints them. apksigner prints the DN in RFC 1779 style
# ("C=US, O=Android, CN=Android Debug"): attributes separated by "," or "+", a value with special characters in double
# quotes with \" and \\ escaped; a backslash escape outside quotes is read as well.
dn_cns() {
  awk '{
    s = $0; n = length(s); i = 1
    while (i <= n) {
      key = ""
      while (i <= n && (c = substr(s, i, 1)) != "=") { key = key c; i++ }
      i++
      while (i <= n && substr(s, i, 1) == " ") i++
      val = ""
      if (substr(s, i, 1) == "\"") {
        i++
        while (i <= n && (c = substr(s, i, 1)) != "\"") {
          if (c == "\\") { i++; c = substr(s, i, 1) }
          val = val c; i++
        }
        while (i <= n && (c = substr(s, i, 1)) != "," && c != "+") i++
      } else {
        while (i <= n && (c = substr(s, i, 1)) != "," && c != "+") {
          if (c == "\\") { i++; c = substr(s, i, 1) }
          val = val c; i++
        }
        sub(/ +$/, "", val)
      }
      i++
      gsub(/^ +| +$/, "", key)
      if (toupper(key) == "CN") print val
    }
  }'
}
# A value as a Markdown code span in a table cell: the fence is longer than any backtick run in it, | is escaped.
code_cell() {
  local fence='`' span
  while [[ "$1" == *"$fence"* ]]; do fence+='`'; done
  if [ "$fence" = '`' ]; then span="$fence$1$fence"; else span="$fence $1 $fence"; fi
  printf '%s' "${span//|/\\|}"
}
cn_cell=""
while IFS= read -r cn; do
  cn_cell="${cn_cell:+$cn_cell, }$(code_cell "$cn")"
done < <(printf '%s\n' "$dns" | dn_cns)
cn_cell="${cn_cell:-— (the DN has no CN)}"

# 3. Which key signed it. Without the keystore secret, or with a key whose alias is androiddebugkey, Gradle builds
# key-less (fork-ready-builds M8).
alias_lower="$(printf '%s' "${KELTKEY_DEV_KEY_ALIAS:-}" | tr '[:upper:]' '[:lower:]')"
if [ "$has_dev_key" = "true" ] && [ "$alias_lower" != "androiddebugkey" ]; then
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
  echo "### Signing certificate of $(basename "$apk")"
  echo "| | |"
  echo "|---|---|"
  echo "| Certificate CN | $cn_cell |"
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
