#!/usr/bin/env bash
# Whether the emulator package and the system image $IMAGE are installed in the revisions of the cache key that
# cache-key.sh read (emulator-image-cache T2, T3): one line per package, also appended to $EVIDENCE/image.txt; exits 1
# when one of them is not.
#
# Usage: revisions.sh ‹when› (the lines' prefix, for example "restored").
# Environment: ANDROID_HOME (the runner image's SDK), EVIDENCE (a folder for image.txt), IMAGE, IMAGE_REVISION and
# EMULATOR_REVISION (the outputs image, image-revision and emulator-revision of cache-key.sh).
set -euo pipefail
when=${1:?}
: "${ANDROID_HOME:?}" "${EVIDENCE:?}" "${IMAGE:?}" "${IMAGE_REVISION:?}" "${EMULATOR_REVISION:?}"
mkdir -p "$EVIDENCE"

installed=$("$ANDROID_HOME/cmdline-tools/latest/bin/sdkmanager" --list_installed 2>/dev/null)
rc=0
for package in "emulator=$EMULATOR_REVISION" "$IMAGE=$IMAGE_REVISION"; do
  expected=${package#*=}
  package=${package%%=*}
  found=$(awk -F'|' -v p="$package" '{ gsub(/[ \t\r]/, "", $1); gsub(/[ \t\r]/, "", $2) } $1 == p { print $2; exit }' <<< "$installed")
  if [ "$found" = "$expected" ]; then
    echo "$when: $package $expected installed" | tee -a "$EVIDENCE/image.txt"
  else
    echo "$when: $package $expected not installed (installed: ${found:-none})" | tee -a "$EVIDENCE/image.txt"
    rc=1
  fi
done
exit "$rc"
