#!/usr/bin/env bash
# The download of one API level's cache entry in the job apks of emulator-checks, after its lookup missed
# (emulator-image-cache M3, T3): sdkmanager downloads the emulator package and the system image $IMAGE, and the script
# ends with an error that names the cause when the download fails or installs other revisions than the cache key's.
# The job then saves both folders under the key and looks the entry up again. sdkmanager's output goes to
# $EVIDENCE/sdkmanager.log.
#
# Environment: API (34 or 37), EVIDENCE (a folder for the logs), ANDROID_HOME (the runner image's SDK), IMAGE,
# IMAGE_REVISION and EMULATOR_REVISION (the outputs image, image-revision and emulator-revision of cache-key.sh).
set -euo pipefail
: "${API:?}" "${EVIDENCE:?}" "${ANDROID_HOME:?}" "${IMAGE:?}" "${IMAGE_REVISION:?}" "${EMULATOR_REVISION:?}"
here=$(dirname "$0")
sdk="$ANDROID_HOME/cmdline-tools/latest/bin"
mkdir -p "$EVIDENCE"
log="$EVIDENCE/sdkmanager.log"

yes | "$sdk/sdkmanager" --licenses >/dev/null || true
echo "API $API: the cache holds no entry; sdkmanager downloads emulator $EMULATOR_REVISION and $IMAGE $IMAGE_REVISION"
if ! "$sdk/sdkmanager" "emulator" "$IMAGE" > "$log" 2>&1; then
  tail -n 20 "$log"
  cause=$(tr '\r' '\n' < "$log" | grep -v -E '^[[:space:]]*(\[|$)' | tail -n 1 | cut -c1-300)
  echo "::error::API $API: sdkmanager could not download the emulator and $IMAGE: ${cause:-no message}"
  exit 1
fi
"$here/revisions.sh" "after sdkmanager" \
  || { echo "::error::API $API: sdkmanager installed other revisions than the cache key's"; exit 1; }
