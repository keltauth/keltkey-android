#!/usr/bin/env bash
# Downloads D, N, R and I from the build-apk run $BUILD_RUN into $APKS as D.apk, N.apk, R.apk and I.apk, and records
# each in apks.json (emulator-checks T2, T3). The job plan has checked the run and its artifacts.
#
# Environment: BUILD_RUN, APKS, GH_TOKEN (actions: read), GITHUB_REPOSITORY, ANDROID_HOME, BUILD_TOOLS_VERSION.
set -euo pipefail
: "${BUILD_RUN:?}" "${APKS:?}" "${GH_TOKEN:?}" "${GITHUB_REPOSITORY:?}"
[[ "$BUILD_RUN" =~ ^[0-9]+$ ]] || { echo "::error::BUILD_RUN is not a run number"; exit 1; }
here=$(dirname "$0")
mkdir -p "$APKS"
gh api "repos/$GITHUB_REPOSITORY/actions/runs/$BUILD_RUN" \
  --jq '"build-apk run \(.id): \(.event) on \(.head_branch) at \(.head_sha), \(.conclusion)"' | tee "$APKS/apks.txt"
for pair in D:keltkey-dev-logging-apk N:keltkey-dev-nolog-apk R:keltkey-fakerelease-apk I:keltkey-dev-insecure-apk; do
  name=${pair%%:*}
  artifact=${pair#*:}
  id=$(gh api "repos/$GITHUB_REPOSITORY/actions/runs/$BUILD_RUN/artifacts?name=$artifact" --jq '.artifacts[0].id')
  gh api "repos/$GITHUB_REPOSITORY/actions/artifacts/$id/zip" > "$APKS/$artifact.zip"
  unzip -o -q "$APKS/$artifact.zip" -d "$APKS/$artifact"
  apks=("$APKS/$artifact"/*.apk)
  [ "${#apks[@]}" -eq 1 ] && [ -f "${apks[0]}" ] || { echo "::error::$artifact holds ${#apks[@]} APKs, not one"; exit 1; }
  echo "$name: $artifact (artifact $id), $(basename "${apks[0]}")" | tee -a "$APKS/apks.txt"
  cp "${apks[0]}" "$APKS/$name.apk"
  rm -r "${APKS:?}/$artifact" "$APKS/$artifact.zip"
  "$here/record-apk.sh" "$name" "$name.apk"
done
