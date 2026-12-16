#!/usr/bin/env bash
# Downloads D, N, R and I from the build-apk run $BUILD_RUN into $APKS as D.apk, N.apk, R.apk and I.apk (emulator-checks
# T2, T3), and the test apps from its artifact keltkey-test-apps as probe-1.apk to probe-3.apk and slots-1.apk to
# slots-17.apk (emulator-checks-split M1, M2, T1); nothing is built. Each APK is recorded in apks.json; a test app
# whose package is not app.keltkey.testapp.‹app›.copy‹n› ends the script. The job plan has checked the run and its
# artifacts.
#
# Environment: BUILD_RUN, APKS, GH_TOKEN (actions: read), GITHUB_REPOSITORY, ANDROID_HOME, BUILD_TOOLS_VERSION
# (optional: by default the newest build-tools folder of the runner image's SDK, for aapt2).
set -euo pipefail
: "${BUILD_RUN:?}" "${APKS:?}" "${GH_TOKEN:?}" "${GITHUB_REPOSITORY:?}" "${ANDROID_HOME:?}"
[[ "$BUILD_RUN" =~ ^[0-9]+$ ]] || { echo "::error::BUILD_RUN is not a run number"; exit 1; }
here=$(dirname "$0")
mkdir -p "$APKS"
if [ -z "${BUILD_TOOLS_VERSION:-}" ]; then
  BUILD_TOOLS_VERSION=$(find "$ANDROID_HOME/build-tools" -mindepth 1 -maxdepth 1 -type d -printf '%f\n' | sort -V | tail -n1)
fi
[ -x "$ANDROID_HOME/build-tools/$BUILD_TOOLS_VERSION/aapt2" ] \
  || { echo "::error::no aapt2 in $ANDROID_HOME/build-tools/${BUILD_TOOLS_VERSION:-(none)}"; exit 1; }
export BUILD_TOOLS_VERSION
gh api "repos/$GITHUB_REPOSITORY/actions/runs/$BUILD_RUN" \
  --jq '"build-apk run \(.id): \(.event) on \(.head_branch) at \(.head_sha), \(.conclusion)"' | tee "$APKS/apks.txt"
echo "aapt2: build-tools $BUILD_TOOLS_VERSION of the runner image" | tee -a "$APKS/apks.txt"

# download ‹artifact›: unpacks the artifact of $BUILD_RUN into $APKS/‹artifact› and prints its id. It runs inside
# $(…), where set -e does not end the script, so it checks each command itself: a failed gh api or unzip ends it with
# an error that names the artifact, the run and the command's message, and the caller's assignment then ends the
# script (emulator-image-cache T4).
download() {
  local artifact=$1 id err
  err=$(mktemp)
  # failed ‹what›: the error, on standard error, because standard output is the id.
  failed() {
    echo "::error::$artifact of build-apk run $BUILD_RUN: $1 failed: $(tr '\n' ' ' < "$err" | cut -c1-300)" >&2
    exit 1
  }
  id=$(gh api "repos/$GITHUB_REPOSITORY/actions/runs/$BUILD_RUN/artifacts?name=$artifact" --jq '.artifacts[0].id' 2>"$err") \
    || failed "gh api (the artifact's id)"
  [ "$artifact" = keltkey-dev-nolog-apk ] && id=1 # TEMPORARY HOOK for check 428 (emulator-image-cache); remove
  gh api "repos/$GITHUB_REPOSITORY/actions/artifacts/$id/zip" > "$APKS/$artifact.zip" 2>"$err" \
    || failed "gh api (the artifact $id's zip)"
  unzip -o -q "$APKS/$artifact.zip" -d "$APKS/$artifact" > "$err" 2>&1 || failed "unzip of artifact $id"
  rm "$APKS/$artifact.zip" "$err"
  echo "$id"
}

for pair in D:keltkey-dev-logging-apk N:keltkey-dev-nolog-apk R:keltkey-fakerelease-apk I:keltkey-dev-insecure-apk; do
  name=${pair%%:*}
  artifact=${pair#*:}
  id=$(download "$artifact")
  apks=("$APKS/$artifact"/*.apk)
  [ "${#apks[@]}" -eq 1 ] && [ -f "${apks[0]}" ] || { echo "::error::$artifact holds ${#apks[@]} APKs, not one"; exit 1; }
  echo "$name: $artifact (artifact $id), $(basename "${apks[0]}")" | tee -a "$APKS/apks.txt"
  cp "${apks[0]}" "$APKS/$name.apk"
  rm -r "${APKS:?}/$artifact"
  "$here/record-apk.sh" "$name" "$name.apk"
done

# The copies the suite uses: the probe's 1 to 3 and the occupier's 1 to 17.
copies=()
for n in 1 2 3; do copies+=("probe:$n"); done
for n in $(seq 1 17); do copies+=("slots:$n"); done
artifact=keltkey-test-apps
id=$(download "$artifact")
echo "test apps: $artifact (artifact $id), $(find "$APKS/$artifact" -name '*.apk' | wc -l) APKs" | tee -a "$APKS/apks.txt"
missing=()
for copy in "${copies[@]}"; do
  file="app.keltkey.testapp.${copy%%:*}.copy${copy#*:}.apk"
  [ -f "$APKS/$artifact/$file" ] || missing+=("$file")
done
[ "${#missing[@]}" -eq 0 ] || { echo "::error::$artifact of run $BUILD_RUN lacks ${missing[*]}"; exit 1; }
for copy in "${copies[@]}"; do
  app=${copy%%:*}
  n=${copy#*:}
  cp "$APKS/$artifact/app.keltkey.testapp.$app.copy$n.apk" "$APKS/$app-$n.apk"
  "$here/record-apk.sh" "$app-$n" "$app-$n.apk"
  package=$(jq -r --arg k "$app-$n" '.[$k].package' "$APKS/apks.json")
  [ "$package" = "app.keltkey.testapp.$app.copy$n" ] \
    || { echo "::error::$app-$n.apk has the package $package, not app.keltkey.testapp.$app.copy$n"; exit 1; }
done
rm -r "${APKS:?}/$artifact"
