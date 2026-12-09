#!/usr/bin/env bash
# Builds the test apps for the emulator jobs (emulator-checks M19, T11) and records each APK in $APKS/apks.json: the
# probe as probe.apk with its copies 2 and 3 (probe-2.apk, probe-3.apk), and the occupier as slots.apk with the copies
# in $OCCUPIER_COPIES (slots-‹n›.apk). Each test app's gradle.properties sets strict dependency verification and its
# settings.gradle.kts fails a build in another mode (test-app-verification M1). Every build writes the same APK path,
# so each APK is copied right after its build.
#
# Environment: APKS, OCCUPIER_COPIES (copy numbers separated by spaces; default 2 to 17), ANDROID_HOME,
# BUILD_TOOLS_VERSION.
set -euo pipefail
: "${APKS:?}"
here=$(dirname "$0")
mkdir -p "$APKS"

# build ‹folder› ‹name› [‹copy›]
build() {
  local folder=$1 name=$2 copy=${3:-}
  ./gradlew --no-daemon -p "tools/test-apps/$folder" assembleDebug ${copy:+"-Pcopy=$copy"}
  local file="$name${copy:+-$copy}.apk"
  cp "tools/test-apps/$folder/app/build/outputs/apk/debug/app-debug.apk" "$APKS/$file"
  "$here/record-apk.sh" "${file%.apk}" "$file"
}

build probe probe
for n in 2 3; do build probe probe "$n"; done
build slot-occupier slots
for n in ${OCCUPIER_COPIES:-$(seq -s ' ' 2 17)}; do build slot-occupier slots "$n"; done
