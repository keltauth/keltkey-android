#!/usr/bin/env bash
# Regenerates gradle/verification-metadata.xml and accepts the result only when it adds new entries
# (dependency-verification M4, M5, M13, T2, T6, design §5.1 and §5.4), or runs the same task sets strictly
# (verification-in-build-apk T4). Run it after changing a dependency, with the environment of
# .kiro/steering/keltkey-build-env.md.
#
# Usage: docs/scripts/update-verification-metadata.sh [--verify | --no-compare]
#
# The five task sets: prepareDebugKeystore; help assembleDev testDevDebugUnitTest lintDevDebug; LOGGING=off
# assembleDev; LOGGING=off assembleRelease bundleRelease with placeholder release variables; resolveAapt2AllOs
# (aapt2-all-os.init.gradle.kts). Each runs with --no-daemon --refresh-dependencies.
#
# Without an option (local): key-less, with the build variables unset, and with --write-verification-metadata sha256;
# resolveAapt2AllOs only when the file lacks an aapt2 jar of Linux, macOS or Windows. compare-verification-metadata.sh
# then decides; a refused update or a failed Gradle call restores the previous file, and the refused one is kept as
# build/verification-metadata/refused.xml (exit 1).
#
# --no-compare (job build of build-apk.yml, write mode): the same write runs; the written file stays in place and is
# not compared, because the caller compares it with the base commit's file.
#
# --verify (job build of build-apk.yml, strict mode; also locally): the five task sets without
# --write-verification-metadata, so Gradle fails on a missing or different checksum. Only LOGGING is unset; the
# caller's APPLICATION_ID, DEVELOPER_NAME, DEVELOPER_EMAIL, PR_NUMBER and PR_HEAD_SHA reach the dev builds.
# resolveAapt2AllOs resolves every aapt2 version the file lists. The metadata file is never written; the dev APKs are
# copied to build/verification-metadata/apks/logging/ and .../nolog/.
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
if [ ! -f "$file" ]; then
  echo "gradle/verification-metadata.xml is missing. It is created once by hand (dependency-verification design §4)."
  exit 2
fi

# 2. The previous file. Locally it is restored whenever the script ends before the comparison has a result.
work=build/verification-metadata
mkdir -p "$work"
old="$work/old.xml"
restore=0
if [ "$mode" = local ]; then
  cp "$file" "$old"
  restore=1
fi
on_exit() {
  if [ "$restore" -eq 1 ]; then
    cp "$old" "$file"
    echo "Generation failed; gradle/verification-metadata.xml is unchanged."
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

# 4.5. aapt2 for all three systems (M3, T3). The write runs: every aapt2 version that lacks one of the three jars.
# The strict runs: every aapt2 version the file lists, so a missing or wrong jar of any system fails.
if [ "$mode" = verify ]; then
  aapt2="$(awk '
    /^[ \t]*<component group="com\.android\.tools\.build" name="aapt2" version="[^"]*">$/ {
      split($0, p, "\""); printf "%s%s", sep, p[6]; sep = ","
    }
  ' "$file")"
  if [ -z "$aapt2" ]; then
    echo "gradle/verification-metadata.xml lists no aapt2 version."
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
  ' "$file")"
fi
if [ -n "$aapt2" ]; then
  gradle --init-script docs/scripts/aapt2-all-os.init.gradle.kts "-PkeltkeyAapt2Versions=$aapt2" resolveAapt2AllOs
fi

if [ "$mode" = verify ]; then
  echo "All five task sets passed in strict mode. The dev APKs are in build/verification-metadata/apks/."
  exit 0
fi
if [ "$mode" = no-compare ]; then
  echo "The verification metadata was regenerated; the caller compares it."
  exit 0
fi

# 5. The comparison (design §5.3).
status=0
result="$(docs/scripts/compare-verification-metadata.sh "$old" "$file")" || status=$?
restore=0

note="The dev APK in app/build/outputs/apk/dev is now the dev build without logging; ./gradlew assembleDev builds the one with logging again."
case "$status" in
  0)
    echo "gradle/verification-metadata.xml is unchanged."
    echo "$note" ;;
  10)
    printf '%s\n' "$result"
    echo "Review the new checksums with git diff gradle/verification-metadata.xml, then commit the file."
    echo "$note" ;;
  *)
    cp "$file" "$work/refused.xml"
    cp "$old" "$file"
    printf '%s\n' "$result"
    echo "The update was refused (dependency-verification M5). gradle/verification-metadata.xml is unchanged; the refused" \
      "file is build/verification-metadata/refused.xml."
    exit 1 ;;
esac
