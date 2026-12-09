#!/usr/bin/env bash
# Regenerates the three verification metadata files and accepts the result only when it adds new entries
# (dependency-verification M4, M5, M13, T2, T6, design §5.1 and §5.4; test-app-verification M1, T1, design §1), or
# runs the same builds strictly (verification-in-build-apk T4). Run it after changing a dependency, with the
# environment of .kiro/steering/keltkey-build-env.md.
#
# Usage: docs/scripts/update-verification-metadata.sh [--verify | --no-compare]
#
# The three files: gradle/verification-metadata.xml of the app's build, and gradle/verification-metadata.xml of each
# test app, tools/test-apps/probe and tools/test-apps/slot-occupier. Each build writes and reads only its own file.
#
# The app's five task sets: prepareDebugKeystore; help assembleDev testDevDebugUnitTest lintDevDebug; LOGGING=off
# assembleDev; LOGGING=off assembleRelease bundleRelease with placeholder release variables; resolveAapt2AllOs
# (aapt2-all-os.init.gradle.kts). Then, for each test app, -p ‹test app› assembleDebug and -p ‹test app›
# resolveAapt2AllOs. Each runs with --no-daemon --refresh-dependencies.
#
# Without an option (local): key-less, with the build variables unset, and with --write-verification-metadata sha256;
# resolveAapt2AllOs only when the build's file lacks an aapt2 jar of Linux, macOS or Windows.
# compare-verification-metadata.sh then decides for each file; a refusal of any file or a failed Gradle call restores
# all three previous files, and a refused file is kept as build/verification-metadata/refused.xml (the app's) or
# build/verification-metadata/refused-‹test app›.xml (exit 1).
#
# --no-compare (job build of build-apk.yml, write mode): the same write runs; the written files stay in place and are
# not compared, because the caller compares them with the base commit's files.
#
# --verify (job build of build-apk.yml, strict mode; also locally): the same builds without
# --write-verification-metadata, so Gradle fails on a missing or different checksum. Only LOGGING is unset; the
# caller's APPLICATION_ID, DEVELOPER_NAME, DEVELOPER_EMAIL, PR_NUMBER and PR_HEAD_SHA reach the dev builds.
# resolveAapt2AllOs resolves every aapt2 version the build's file lists. No metadata file is ever written; the dev APKs
# are copied to build/verification-metadata/apks/logging/ and .../nolog/.
#
# Bash 3.2 and BSD tools.
set -euo pipefail
export LC_ALL=C

usage() {
  echo "usage: docs/scripts/update-verification-metadata.sh [--verify | --no-compare]"
  exit 2
}
mode=local
if [ "$#" -eq 1 ] && [ "$1" = "--verify" ]; then
  mode=verify
elif [ "$#" -eq 1 ] && [ "$1" = "--no-compare" ]; then
  mode=no-compare
elif [ "$#" -ne 0 ]; then
  usage
fi

scripts="$(cd "$(dirname "$0")" && pwd)"
cd "$(git -C "$scripts" rev-parse --show-toplevel)"
file=gradle/verification-metadata.xml
test_apps="probe slot-occupier"
app_file() { printf 'tools/test-apps/%s/gradle/verification-metadata.xml' "$1"; }
if [ ! -f "$file" ]; then
  echo "gradle/verification-metadata.xml is missing. It is created once by hand (dependency-verification design §4)."
  exit 2
fi
for app in $test_apps; do
  if [ ! -f "$(app_file "$app")" ]; then
    echo "$(app_file "$app") is missing. It is created once with the allowed head and an empty <components>" \
      "(test-app-verification T1)."
    exit 2
  fi
done

# 2. The previous files. Locally they are restored whenever the script ends before the comparison has a result.
work=build/verification-metadata
mkdir -p "$work"
old="$work/old.xml"
restore=0
restore_all() {
  cp "$old" "$file"
  for app in $test_apps; do cp "$work/old-$app.xml" "$(app_file "$app")"; done
}
if [ "$mode" = local ]; then
  cp "$file" "$old"
  for app in $test_apps; do cp "$(app_file "$app")" "$work/old-$app.xml"; done
  restore=1
fi
on_exit() {
  if [ "$restore" -eq 1 ]; then
    restore_all
    echo "Generation failed; the three verification metadata files are unchanged."
  fi
}
trap on_exit EXIT
trap 'exit 130' INT TERM

# 3. The write runs build key-less: no build variable reaches Gradle. The strict runs keep the caller's configuration
# for the dev builds (verification-in-build-apk T4).
if [ "$mode" = verify ]; then
  unset LOGGING
  prefix="./gradlew --no-daemon --refresh-dependencies"
  apks="$work/apks"
  rm -rf "$apks/logging" "$apks/nolog"
  mkdir -p "$apks/logging" "$apks/nolog"
else
  unset APPLICATION_ID DEVELOPER_NAME DEVELOPER_EMAIL LOGGING PR_NUMBER PR_HEAD_SHA
  prefix="./gradlew --no-daemon --refresh-dependencies --write-verification-metadata sha256"
fi

# --refresh-dependencies: with a warm Gradle cache, Gradle reuses parsed POMs and reads no imported BOM or parent POM
# again, so without it the file would lack entries that a build with an empty Gradle home needs, and a strict run
# would not check them.
gradle() {
  local status=0
  echo "> $prefix $*"
  $prefix "$@" || status=$?
  if [ "$status" -ne 0 ]; then exit "$status"; fi
}

# aapt2 for all three systems (dependency-verification M3, T3): resolveAapt2AllOs for the build of the project folder
# $1 (empty: the app's build) with the metadata file $2. The write runs: every aapt2 version that lacks one of the
# three jars. The strict runs: every aapt2 version the file lists, so a missing or wrong jar of any system fails.
aapt2_all_os() {
  local aapt2
  if [ "$mode" = verify ]; then
    aapt2="$(awk '
      /^[ \t]*<component group="com\.android\.tools\.build" name="aapt2" version="[^"]*">$/ {
        split($0, p, "\""); printf "%s%s", sep, p[6]; sep = ","
      }
    ' "$2")"
    if [ -z "$aapt2" ]; then
      echo "$2 lists no aapt2 version."
      exit 1
    fi
  else
    aapt2="$(awk '
      /^[ \t]*<component group="com\.android\.tools\.build" name="aapt2" version="[^"]*">$/ {
        split($0, p, "\""); v = p[6]; inside = 1; linux = 0; osx = 0; windows = 0; next
      }
      inside && /^[ \t]*<artifact name="/ {
        split($0, p, "\"")
        if (p[2] == "aapt2-" v "-linux.jar") linux = 1
        if (p[2] == "aapt2-" v "-osx.jar") osx = 1
        if (p[2] == "aapt2-" v "-windows.jar") windows = 1
        next
      }
      inside && /^[ \t]*<\/component>$/ {
        inside = 0
        if (!(linux && osx && windows)) { printf "%s%s", sep, v; sep = "," }
      }
    ' "$2")"
  fi
  if [ -n "$aapt2" ]; then
    gradle ${1:+-p "$1"} --init-script "$PWD/docs/scripts/aapt2-all-os.init.gradle.kts" \
      "-PkeltkeyAapt2Versions=$aapt2" resolveAapt2AllOs
  fi
}

# 4. The task sets of M4. A key-less build without debug.keystore stops after creating it (fork-ready-builds M11).
gradle prepareDebugKeystore
gradle help assembleDev testDevDebugUnitTest lintDevDebug
if [ "$mode" = verify ]; then cp app/build/outputs/apk/dev/*-logging*.apk "$apks/logging/"; fi
LOGGING=off gradle assembleDev
if [ "$mode" = verify ]; then cp app/build/outputs/apk/dev/*-nolog*.apk "$apks/nolog/"; fi
# An unsigned release build; app.keltkey has its list folder, so checkReleaseVariables and the list checks pass.
LOGGING=off APPLICATION_ID=app.keltkey DEVELOPER_NAME="Dependency verification" \
  DEVELOPER_EMAIL=placeholder@example.invalid RELEASE_VERSION_CODE=1 RELEASE_VERSION_NAME=0.0.0 \
  gradle assembleRelease bundleRelease
aapt2_all_os "" "$file"

# 4.5. The test apps (test-app-verification M1, T1): each is a build of its own, which writes and reads only its file.
for app in $test_apps; do
  gradle -p "tools/test-apps/$app" assembleDebug
  aapt2_all_os "tools/test-apps/$app" "$(app_file "$app")"
done

if [ "$mode" = verify ]; then
  echo "The app's five task sets and both test apps passed in strict mode. The dev APKs are in" \
    "build/verification-metadata/apks/."
  exit 0
fi
if [ "$mode" = no-compare ]; then
  echo "The verification metadata was regenerated; the caller compares it."
  exit 0
fi

# 5. The comparison (design §5.3), for each file against its previous version.
refused=0
added=""
report=""
compare_one() { # PREVIOUS FILE REFUSED_COPY
  local status=0 result
  result="$(docs/scripts/compare-verification-metadata.sh "$1" "$2")" || status=$?
  case "$status" in
    0)
      report="$report$2 is unchanged."$'\n' ;;
    10)
      report="$report$2:"$'\n'"$result"$'\n'
      added="$added $2" ;;
    *)
      cp "$2" "$3"
      report="$report$2 was refused; the refused file is $3:"$'\n'"$result"$'\n'
      refused=1 ;;
  esac
}
compare_one "$old" "$file" "$work/refused.xml"
for app in $test_apps; do
  compare_one "$work/old-$app.xml" "$(app_file "$app")" "$work/refused-$app.xml"
done
restore=0
printf '%s' "$report"

if [ "$refused" -eq 1 ]; then
  restore_all
  echo "The update was refused (dependency-verification M5). The three verification metadata files are unchanged."
  exit 1
fi
if [ -n "$added" ]; then
  echo "Review the new checksums with git diff$added, then commit the files."
fi
echo "The dev APK in app/build/outputs/apk/dev is now the dev build without logging; ./gradlew assembleDev builds the one with logging again."
