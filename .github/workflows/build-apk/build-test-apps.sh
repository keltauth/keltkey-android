#!/usr/bin/env bash
# Builds the test apps for the artifact keltkey-test-apps (build-test-apps M2-M4, T3): the probe as copies 1 to 3 and
# the slot occupier as copies 1 to 17, one Gradle call per copy, each with -Pcopy=‹n›. Each test app's
# gradle.properties sets strict dependency verification and its settings.gradle.kts fails a build in another mode
# (test-app-verification M1). Every build writes the same APK path, so each APK is checked with aapt2 and copied to
# test-apps/‹application id›.apk right after its build. Gradle signs them with the job's debug key.
#
# Environment: ANDROID_HOME, BUILD_TOOLS_VERSION.
set -euo pipefail
aapt2="$ANDROID_HOME/build-tools/$BUILD_TOOLS_VERSION/aapt2"
mkdir -p test-apps

# build ‹folder› ‹label› ‹copy›
build() {
  local folder=$1 label="$2 $3" id="app.keltkey.testapp.$1.copy$3"
  local apk="tools/test-apps/$folder/app/build/outputs/apk/debug/app-debug.apk"
  ./gradlew --no-daemon -p "tools/test-apps/$folder" assembleDebug "-Pcopy=$3"
  local badging package found
  badging=$("$aapt2" dump badging "$apk")
  package=$(sed -n "s/^package: name='\([^']*\)'.*/\1/p" <<< "$badging")
  found=$(sed -n "s/^application: label='\([^']*\)'.*/\1/p" <<< "$badging")
  if [ "$package" != "$id" ] || [ "$found" != "$label" ]; then
    echo "::error::$apk has the package '$package' and the label '$found', expected '$id' and '$label'."
    exit 1
  fi
  cp "$apk" "test-apps/$id.apk"
}

for n in 1 2 3; do build probe Probe "$n"; done
for n in $(seq 1 17); do build slots Slots "$n"; done
