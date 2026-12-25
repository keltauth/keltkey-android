#!/usr/bin/env bash
# Tests check-bundle.sh (play-release-build T8, design §14.1; the copy of cloud-hsm-signing T3) in temporary
# repository roots with a zip as the bundle and a stub aapt2. Run by tests.yml (job play-hsm-bundle-check) and by hand:
# .github/workflows/prepare-play-hsm/check-bundle-test.sh
set -euo pipefail
export LC_ALL=C

script="$(cd "$(dirname "$0")" && pwd)/check-bundle.sh"
top="$(mktemp -d "${TMPDIR:-/tmp}/check-bundle-test.XXXXXX")"
trap 'rm -rf "$top"' EXIT
failures=0

# The stub aapt2: checks that its zip holds both files at the top, then exits with STUB_EXIT or prints STUB_BADGING.
export ANDROID_HOME="$top/sdk" BUILD_TOOLS_VERSION=37.0.0
mkdir -p "$ANDROID_HOME/build-tools/37.0.0"
cat > "$ANDROID_HOME/build-tools/37.0.0/aapt2" <<'EOF'
#!/usr/bin/env bash
set -euo pipefail
[ "$1 $2" = "dump badging" ] || { echo "stub aapt2: unexpected arguments $*" >&2; exit 9; }
listing="$(unzip -l "$3")"
for file in AndroidManifest.xml resources.pb; do
  grep -qE "  $file\$" <<<"$listing" || { echo "stub aapt2: no $file at the top of $3" >&2; exit 8; }
done
if [ -n "${STUB_EXIT:-}" ]; then
  echo "stub aapt2: failing" >&2
  exit "$STUB_EXIT"
fi
printf '%s\n' "$STUB_BADGING"
EOF
chmod +x "$ANDROID_HOME/build-tools/37.0.0/aapt2"

# root NAME FILE...: a repository root whose bundle holds the given files of base/ (none: no bundle at all).
root() {
  local dir="$top/$1" content="$top/content-$1" file
  shift
  mkdir -p "$dir" "$content"
  if [ "$#" -gt 0 ]; then
    for file in "$@"; do
      mkdir -p "$(dirname "$content/$file")"
      echo "$file" > "$content/$file"
    done
    mkdir -p "$dir/app/build/outputs/bundle/release"
    (cd "$content" && zip -q -r "$dir/app/build/outputs/bundle/release/app-release.aab" .)
  fi
  printf '%s' "$dir"
}

BADGING="package: name='app.keltkey' versionCode='1020300' versionName='1.2.3' platformBuildVersionName='16' \
platformBuildVersionCode='37' compileSdkVersion='37' compileSdkVersionCodename='16'
sdkVersion:'26'"
SUMMARY='### Release bundle
| | |
|---|---|
| Package | `app.keltkey` |
| versionCode | 1020300 |
| versionName | `1.2.3` |'

# check NAME ROOT WANT_STATUS WANT_TEXT [VARIABLE=VALUE...]: runs the script in ROOT with the expected values
# app.keltkey, 1020300, 1.2.3 and the stub's default badging, overridden by the given variables.
check() {
  local name="$1" dir="$2" want_status="$3" want_text="$4" status=0 out problem="" temp="$top/temp-$1"
  shift 4
  mkdir -p "$temp"
  : > "$top/summary-$name"
  out="$(cd "$dir" && env TMPDIR="$temp" GITHUB_STEP_SUMMARY="$top/summary-$name" APPLICATION_ID=app.keltkey \
    RELEASE_VERSION_CODE=1020300 RELEASE_VERSION_NAME=1.2.3 STUB_BADGING="$BADGING" "$@" "$script" 2>&1)" ||
    status=$?
  local summary
  summary="$(cat "$top/summary-$name")"
  if [ "$status" -ne "$want_status" ]; then problem="exit $status, expected $want_status"
  elif [[ "$out" != *"$want_text"* ]]; then problem="output lacks: $want_text"
  elif [ "$want_status" -eq 0 ] && [ "$summary" != "$SUMMARY" ]; then problem="wrong summary: $summary"
  elif [ "$want_status" -ne 0 ] && [ -n "$summary" ]; then problem="a failure wrote a summary"
  elif [ -n "$(ls -A "$temp")" ]; then problem="the temporary folder was not removed"
  fi
  if [ -n "$problem" ]; then
    echo "FAIL $name: $problem; output:"
    printf '%s\n' "$out" | sed 's/^/  | /'
    failures=$((failures + 1))
  else
    echo "ok   $name"
  fi
}

full="$(root full base/manifest/AndroidManifest.xml base/resources.pb base/dex/classes.dex)"
no_resources="$(root no-resources base/manifest/AndroidManifest.xml base/dex/classes.dex)"
missing="$(root missing)"

check equal "$full" 0 "The bundle is app.keltkey, versionCode 1020300, versionName 1.2.3."
check package "$full" 1 "::error::The bundle's package is app.keltkey, not app.keltkey.other." \
  APPLICATION_ID=app.keltkey.other
check version-code "$full" 1 "::error::The bundle's versionCode is 1020300, not 1020301." RELEASE_VERSION_CODE=1020301
check version-name "$full" 1 "::error::The bundle's versionName is 1.2.3, not 1.2.4." RELEASE_VERSION_NAME=1.2.4
check bundle-missing "$missing" 1 "::error::app/build/outputs/bundle/release/app-release.aab is missing."
check resources-missing "$no_resources" 1 \
  "::error::app-release.aab has no base/manifest/AndroidManifest.xml or base/resources.pb."
check aapt2-fails "$full" 1 "::error::aapt2 could not read the bundle's manifest." STUB_EXIT=1
check aapt2-stderr "$full" 1 "stub aapt2: failing" STUB_EXIT=1
check no-package-line "$full" 1 "::error::aapt2 could not read the bundle's manifest." \
  STUB_BADGING="application-label:'KeltKey'"

if [ "$failures" -gt 0 ]; then
  echo "$failures test(s) failed."
  exit 1
fi
echo "All tests of check-bundle.sh passed."
