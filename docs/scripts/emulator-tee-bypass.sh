#!/bin/sh
# Sets or removes the TEE gate's bypass file of the KeltKey dev builds on the emulator
# (spec tee-hardware-gate M8, M10; see TECHNICAL.md, Emulator).
#
# Usage: docs/scripts/emulator-tee-bypass.sh [--install] set|remove [package]
#
#   set        creates /sdcard/Android/data/<package>/files/bypass_tee_gate: KeltKey skips the TEE gate
#   remove     deletes it: KeltKey shows the TEE gate again
#   --install  first installs the dev APK of the last ./gradlew assembleDev
#              (app/build/outputs/apk/dev/<application id>-logging.apk or -nolog.apk) on the emulator with
#              adb -e install -r, then sets or removes the file as without it
#
# Only the emulator is changed (adb -e), never a connected phone. Without a package, the script acts on every
# KeltKey dev build installed on the emulator: localhost.keltkey.k<khash7>, invalid.keltkey.pr<n>.k<khash7> and
# <APPLICATION_ID>.dev for every app id with a folder in app/signing-certificates/ (a build signed with an own key
# needs its certificate there). Then it force-stops each package and starts it, so KeltKey reads the new state at once.
#
# adb is taken from $ANDROID_HOME/platform-tools, then from sdk.dir in local.properties, then from
# ~/Library/Android/sdk (macOS) and ~/Android/Sdk (Linux), then from PATH. Exit status: 0 done, 1 failed, 2 usage.
set -eu

BYPASS_FILE=bypass_tee_gate
ROOT=$(cd "$(dirname "$0")/../.." && pwd -P)
APK_DIR="$ROOT/app/build/outputs/apk/dev"

usage() {
    echo "Usage: $0 [--install] set|remove [package]" >&2
    exit 2
}

fail() {
    echo "$*" >&2
    exit 1
}

# The adb binary, in the order of the header. Prints its path, or fails naming the places it looked.
find_adb() {
    sdk_dir=""
    if [ -f "$ROOT/local.properties" ]; then
        sdk_dir=$(sed -n 's/^[[:space:]]*sdk\.dir[[:space:]]*[=:][[:space:]]*//p' "$ROOT/local.properties" | tail -n 1)
    fi
    for candidate in \
        "${ANDROID_HOME:+$ANDROID_HOME/platform-tools/adb}" \
        "${sdk_dir:+$sdk_dir/platform-tools/adb}" \
        "${HOME:-}/Library/Android/sdk/platform-tools/adb" \
        "${HOME:-}/Android/Sdk/platform-tools/adb"; do
        if [ -n "$candidate" ] && [ -f "$candidate" ] && [ -x "$candidate" ]; then
            echo "$candidate"
            return 0
        fi
    done
    if command -v adb >/dev/null 2>&1; then
        command -v adb
        return 0
    fi
    fail "adb not found. Looked in \$ANDROID_HOME/platform-tools (ANDROID_HOME=${ANDROID_HOME:-unset}), in sdk.dir of" \
        "$ROOT/local.properties (${sdk_dir:-not set}), in ~/Library/Android/sdk/platform-tools," \
        "in ~/Android/Sdk/platform-tools and on PATH. Install the Android SDK platform tools or set ANDROID_HOME."
}

# The app id rules of app/build.gradle.kts; a package name is passed to the emulator's shell only after this check.
valid_package() {
    printf '%s\n' "$1" | grep -Eqx '[A-Za-z][A-Za-z0-9_]*(\.[A-Za-z][A-Za-z0-9_]*)+'
}

# The developer build ids: <folder>.dev for every app id folder in app/signing-certificates/ (fork-ready-builds §4.6).
dev_ids() {
    for folder in "$ROOT"/app/signing-certificates/*; do
        [ -d "$folder" ] || continue
        echo "$(basename "$folder").dev"
    done
}

# The dev APK of the last ./gradlew assembleDev (app/build.gradle.kts names it <application id>-logging.apk or
# <application id>-nolog.apk). Prints its path, or fails unless exactly one is there.
find_apk() {
    count=0
    apk=""
    names=""
    for candidate in "$APK_DIR"/*-logging.apk "$APK_DIR"/*-nolog.apk; do
        [ -f "$candidate" ] || continue
        count=$((count + 1))
        apk=$candidate
        names="${names:+$names, }$(basename "$candidate")"
    done
    if [ "$count" -eq 0 ]; then
        fail "No dev APK in $APK_DIR (looked for <application id>-logging.apk and <application id>-nolog.apk)." \
            "Build one with ./gradlew assembleDev."
    fi
    if [ "$count" -gt 1 ]; then
        fail "$APK_DIR holds several dev APKs ($names); expected one. Delete the stale ones or run" \
            "./gradlew assembleDev again."
    fi
    echo "$apk"
}

install=false
if [ $# -ge 1 ] && [ "$1" = --install ]; then
    install=true
    shift
fi
[ $# -ge 1 ] && [ $# -le 2 ] || usage
action=$1
case $action in
    set | remove) ;;
    *) usage ;;
esac

adb=$(find_adb)
echo "adb: $adb"

if ! state=$("$adb" -e get-state) || [ "$state" != device ]; then
    fail "No emulator ready (adb -e get-state${state:+ reports $state}). Start one emulator; with several running," \
        "adb -e cannot choose."
fi

if [ "$install" = true ]; then
    apk=$(find_apk)
    "$adb" -e install -r "$apk" || fail "Installing $apk on the emulator failed (adb -e install -r)."
    echo "Installed $(basename "$apk") on the emulator."
fi

raw=$("$adb" -e shell pm list packages) || fail "adb -e shell pm list packages failed."
installed=$(printf '%s\n' "$raw" | tr -d '\r' | sed -n 's/^package://p')

if [ $# -eq 2 ]; then
    valid_package "$2" || fail "$2 is not a package name."
    printf '%s\n' "$installed" | grep -Fqx "$2" || fail "$2 is not installed on the emulator."
    packages=$2
else
    ids=$(dev_ids)
    packages=$(printf '%s\n' "$installed" | grep -Ex 'localhost\.keltkey\.k[0-9a-f]{7}|invalid\.keltkey\.pr[1-9][0-9]*\.k[0-9a-f]{7}' || true)
    if [ -n "$ids" ]; then
        packages=$(printf '%s\n%s\n' "$packages" "$(printf '%s\n' "$installed" | grep -Fx "$ids" || true)" | sed '/^$/d')
    fi
    if [ -z "$packages" ]; then
        fail "No KeltKey dev build is installed on the emulator (looked for localhost.keltkey.k<khash7>," \
            "invalid.keltkey.pr<n>.k<khash7>$(printf '%s\n' "$ids" | sed '/^$/d; s/^/, /' | tr -d '\n'))." \
            "Build one with ./gradlew assembleDev and run $0 --install $action, or name the package: $0 $action <package>"
    fi
fi

for package in $packages; do
    dir="/sdcard/Android/data/$package/files"
    if [ "$action" = set ]; then
        "$adb" -e shell "mkdir -p '$dir' && touch '$dir/$BYPASS_FILE'" || fail "$package: could not create $dir/$BYPASS_FILE."
        done_text="bypass file created"
    else
        result=$("$adb" -e shell "if [ -e '$dir/$BYPASS_FILE' ]; then rm '$dir/$BYPASS_FILE' && echo removed; else echo absent; fi") \
            || fail "$package: could not remove $dir/$BYPASS_FILE."
        case $result in
            removed*) done_text="bypass file removed" ;;
            *) done_text="no bypass file there" ;;
        esac
    fi
    "$adb" -e shell am force-stop "$package" || fail "$package: $done_text ($dir/$BYPASS_FILE), but it could not be stopped."
    "$adb" -e shell monkey -p "$package" -c android.intent.category.LAUNCHER 1 >/dev/null 2>&1 \
        || fail "$package: $done_text ($dir/$BYPASS_FILE), stopped, but it could not be started."
    echo "$package: $done_text ($dir/$BYPASS_FILE), stopped and started."
done
