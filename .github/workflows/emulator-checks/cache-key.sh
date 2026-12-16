#!/usr/bin/env bash
# The cache entry of one API level of emulator-checks, read by the job apks, which fills the entry, and by each
# emulator job, which restores it (emulator-image-cache M1, M3, T1, T2): finds the Google Play x86_64 image of API
# $API and the revisions of the image and of the emulator package that sdkmanager would install, and writes to
# GITHUB_OUTPUT the image, both revisions, both folders and the cache key, which holds the API level and both
# revisions. An emulator of the runner image in another revision is removed first, so a restored or downloaded
# emulator is not mixed with its files. The image list goes to $EVIDENCE/system-images.txt.
#
# Environment: API (34 or 37), EVIDENCE (the job's evidence folder, or a folder for the list), ANDROID_HOME (the
# runner image's SDK), GITHUB_OUTPUT.
set -euo pipefail
: "${API:?}" "${EVIDENCE:?}" "${ANDROID_HOME:?}" "${GITHUB_OUTPUT:?}"
mkdir -p "$EVIDENCE"

list=$("$ANDROID_HOME/cmdline-tools/latest/bin/sdkmanager" --list 2>/dev/null)
grep -E "system-images;android-$API[.;]" <<< "$list" | grep x86_64 > "$EVIDENCE/system-images.txt" || true
cat "$EVIDENCE/system-images.txt"

# section ‹heading›: "‹package› ‹revision›" for each package listed under the heading of sdkmanager --list.
section() {
  awk -F'|' -v h="$1" '
    /^[^ ]/ { s = index(tolower($0), tolower(h)) == 1; next }
    s && NF >= 2 {
      gsub(/[ \t\r]/, "", $1); gsub(/[ \t\r]/, "", $2)
      if ($1 != "Path" && $1 !~ /^-+$/) print $1, $2
    }' <<< "$list"
}
available=$(section "Available packages:")
installed=$(section "Installed packages:")

line=$(grep -E "^system-images;android-$API(\.0)?;google_apis_playstore;x86_64 " <<< "$available" | head -n1) || true
if [ -z "$line" ]; then
  echo "::error::no Google Play x86_64 image for API $API"
  exit 1
fi
image=${line%% *}
image_revision=${line#* }
emulator_revision=$(awk '$1 == "emulator" { print $2; exit }' <<< "$available")
[ -n "$emulator_revision" ] || { echo "::error::sdkmanager lists no emulator package"; exit 1; }

runner_emulator=$(awk '$1 == "emulator" { print $2; exit }' <<< "$installed")
if [ -n "$runner_emulator" ] && [ "$runner_emulator" != "$emulator_revision" ]; then
  echo "emulator $runner_emulator of the runner image removed: the job uses $emulator_revision"
  rm -rf "$ANDROID_HOME/emulator"
fi

key="emulator-checks-api$API-image$image_revision-emulator$emulator_revision"
{
  echo "image=$image"
  echo "image-revision=$image_revision"
  echo "emulator-revision=$emulator_revision"
  echo "image-path=$ANDROID_HOME/${image//;//}"
  echo "emulator-path=$ANDROID_HOME/emulator"
  echo "key=$key"
} | tee -a "$GITHUB_OUTPUT"
