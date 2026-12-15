#!/usr/bin/env bash
# Records one APK of the job apks in $APKS/apks.json (emulator-checks T2): its file name, package and label from
# aapt2 dump badging, and its SHA-256; and one line in $APKS/apks.txt. The emulator jobs read the package names from
# apks.json instead of constants.
#
# Usage: record-apk.sh ‹name› ‹file in $APKS›, for example record-apk.sh I I.apk or record-apk.sh probe-1 probe-1.apk
# (the test apps are named probe-‹n› and slots-‹n›, emulator-checks-split T1).
# Environment: APKS, ANDROID_HOME, BUILD_TOOLS_VERSION (apks.sh sets it).
set -euo pipefail
: "${APKS:?}" "${ANDROID_HOME:?}" "${BUILD_TOOLS_VERSION:?}"
name=$1
file=$2
badging=$("$ANDROID_HOME/build-tools/$BUILD_TOOLS_VERSION/aapt2" dump badging "$APKS/$file")
package=$(sed -n "s/^package: name='\([^']*\)'.*/\1/p" <<< "$badging")
label=$(sed -n "s/^application-label:'\(.*\)'$/\1/p" <<< "$badging")
# aapt2 prints no application-label line for the occupier; its label is then read from the application: line.
[ -n "$label" ] || label=$(sed -n "s/^application: label='\([^']*\)'.*/\1/p" <<< "$badging")
sha=$(sha256sum "$APKS/$file" | cut -d' ' -f1)
[ -n "$package" ] || { echo "::error::$file: aapt2 found no package name"; exit 1; }
[ -f "$APKS/apks.json" ] || echo '{}' > "$APKS/apks.json"
jq --arg n "$name" --arg f "$file" --arg p "$package" --arg l "$label" --arg s "$sha" \
  '.[$n] = {file: $f, package: $p, label: $l, sha256: $s}' "$APKS/apks.json" > "$APKS/apks.json.new"
mv "$APKS/apks.json.new" "$APKS/apks.json"
printf '%s\t%s\t%s\t%s\t%s\n' "$name" "$file" "$package" "$label" "$sha" | tee -a "$APKS/apks.txt"
