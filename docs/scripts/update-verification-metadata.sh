#!/usr/bin/env bash
# Regenerates gradle/verification-metadata.xml and accepts the result only when it adds new entries
# (dependency-verification M4, M5, M13, T2, T6, design §5.1 and §5.4). Run it after changing a dependency, with the
# environment of .kiro/steering/keltkey-build-env.md. The CI job verification metadata runs it with --report.
#
# Usage: docs/scripts/update-verification-metadata.sh [--report DIR]
#
# Runs Gradle key-less, with the build variables unset, five times with --refresh-dependencies
# --write-verification-metadata sha256:
# prepareDebugKeystore; help assembleDev testDevDebugUnitTest lintDevDebug; LOGGING=off assembleDev; LOGGING=off
# assembleRelease bundleRelease with placeholder release variables; and, when the file lacks an aapt2 jar of Linux,
# macOS or Windows, resolveAapt2AllOs (aapt2-all-os.init.gradle.kts). compare-verification-metadata.sh then decides.
#
# Without --report: a refused update or a failed Gradle call restores the previous file; the refused one is kept as
# build/verification-metadata/refused.xml (exit 1). With --report DIR: the generated file stays in place and the result
# is written to DIR (result, additions.txt, reasons.txt, diff.txt); exit 0 unless a Gradle call fails.
#
# Bash 3.2 and BSD tools.
set -euo pipefail
export LC_ALL=C

usage() {
  echo "usage: docs/scripts/update-verification-metadata.sh [--report DIR]"
  exit 2
}
report=""
if [ "$#" -eq 2 ] && [ "$1" = "--report" ] && [ -n "$2" ]; then
  report="$2"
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
if [ -n "$report" ]; then
  mkdir -p "$report"
  report="$(cd "$report" && pwd)"
fi

# 2. The previous file. Locally it is restored whenever the script ends before the comparison has a result.
work=build/verification-metadata
mkdir -p "$work"
old="$work/old.xml"
cp "$file" "$old"
restore=0
if [ -z "$report" ]; then restore=1; fi
on_exit() {
  if [ "$restore" -eq 1 ]; then
    cp "$old" "$file"
    echo "Generation failed; gradle/verification-metadata.xml is unchanged."
  fi
}
trap on_exit EXIT
trap 'exit 130' INT TERM

# 3. A key-less build: no signing secret and no build variable reaches Gradle.
unset KELTKEY_DEV_KEYSTORE_FILE KELTKEY_DEV_KEYSTORE_PASSWORD KELTKEY_DEV_KEY_ALIAS KELTKEY_DEV_KEY_PASSWORD \
  APPLICATION_ID DEVELOPER_NAME DEVELOPER_EMAIL LOGGING PR_NUMBER PR_HEAD_SHA

# --refresh-dependencies: with a warm Gradle cache, Gradle reuses parsed POMs and reads no imported BOM or parent POM
# again, so without it the file would lack entries that a build with an empty Gradle home needs.
gradle() {
  local status=0
  echo "> ./gradlew --no-daemon --refresh-dependencies --write-verification-metadata sha256 $*"
  ./gradlew --no-daemon --refresh-dependencies --write-verification-metadata sha256 "$@" || status=$?
  if [ "$status" -ne 0 ]; then exit "$status"; fi
}

# 4. The task sets of M4. A key-less build without debug.keystore stops after creating it (fork-ready-builds M11).
gradle prepareDebugKeystore
gradle help assembleDev testDevDebugUnitTest lintDevDebug
LOGGING=off gradle assembleDev
# An unsigned release build; app.keltkey has its list folder, so checkReleaseVariables and the list checks pass.
LOGGING=off APPLICATION_ID=app.keltkey DEVELOPER_NAME="Dependency verification" \
  DEVELOPER_EMAIL=placeholder@example.invalid gradle assembleRelease bundleRelease

# 4.5. aapt2 for all three systems (M3, T3): every aapt2 version that lacks one of the three jars.
missing_aapt2="$(awk '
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
if [ -n "$missing_aapt2" ]; then
  gradle --init-script docs/scripts/aapt2-all-os.init.gradle.kts "-PkeltkeyAapt2Versions=$missing_aapt2" resolveAapt2AllOs
fi

# 5. The comparison (design §5.3).
status=0
result="$(docs/scripts/compare-verification-metadata.sh "$old" "$file")" || status=$?
restore=0

# diff -u with the labels committed and generated, also with BSD diff; empty when a file is missing.
write_diff() {
  local dir
  if [ ! -f "$old" ] || [ ! -f "$file" ]; then : > "$1"; return 0; fi
  dir="$(mktemp -d "${TMPDIR:-/tmp}/verification-metadata-diff.XXXXXX")"
  cp "$old" "$dir/committed"
  cp "$file" "$dir/generated"
  (cd "$dir" && diff -u committed generated) > "$1" || [ "$?" -eq 1 ]
  rm -rf "$dir"
}

if [ -n "$report" ]; then
  case "$status" in
    0)
      echo unchanged > "$report/result" ;;
    10)
      echo accepted > "$report/result"
      printf '%s\n' "$result" > "$report/additions.txt"
      write_diff "$report/diff.txt" ;;
    *)
      echo refused > "$report/result"
      printf '%s\n' "$result" > "$report/reasons.txt"
      write_diff "$report/diff.txt" ;;
  esac
  echo "Result: $(cat "$report/result")"
  exit 0
fi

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
