#!/bin/sh
# Signs the unsigned developer build that Gradle writes with APPLICATION_ID set, so Gradle never gets the dev key
# (spec post-build-signing M1, M10, T9; insecure-build M13, T14; see TECHNICAL.md, Dev and release builds).
#
# Usage: docs/scripts/sign-dev-apk.sh [--insecure] [--phone]
#        docs/scripts/sign-dev-apk.sh APK...
#
#   (no APK)   takes the one APK that app/build/outputs/apk/dev/output-metadata.json names, the output of the last
#              ./gradlew assembleDev, deletes every other APK and .idsig file there, and signs it when it is an
#              unsigned developer build (<app id>-logging-unsigned.apk or -nolog-unsigned.apk). A key-less build is
#              signed by Gradle already and passes through unsigned.
#   --insecure the same with app/build/outputs/apk/insecure/, the output of the last ./gradlew assembleInsecure.
#   APK...     signs each named <app id>-logging-unsigned.apk or <app id>-nolog-unsigned.apk, for example an unsigned
#              CI artifact, next to it.
#   --phone    then installs the APK on the one phone connected by USB (adb -d install -r).
#
# The output is <app id>-logging.apk or <app id>-nolog.apk next to the input, signed by apksigner of the SDK's
# build-tools 37.0.0 without v1 and v4 signatures. It is kept only when it has exactly one signer whose fingerprint is on
# app/signing-certificates/<list>/certificates.txt and it is aligned for 16 KB pages; otherwise, and when the run
# is interrupted, it is deleted. The list is the app id's own, except that an insecure build <id>.dev.insecure is
# checked against the dev build's list <id>.dev (insecure-build T16).
#
# The keystore is KELTKEY_DEV_KEYSTORE_FILE with the key KELTKEY_DEV_KEY_ALIAS, each from the environment or else
# from the repository's .env. The script reads no password variable (post-build-signing M24): apksigner asks for the
# passphrase on the terminal, or reads it from standard input when that is not a terminal (one APK only).
#
# Exit status: 0 done, 1 failed or interrupted, 2 usage.
set -eu

ROOT=$(cd "$(dirname "$0")/../.." && pwd -P)
BUILD=dev
. "$ROOT/docs/scripts/sdk-tools.sh"

usage() {
    echo "Usage: $0 [--insecure] [--phone]" >&2
    echo "       $0 APK..." >&2
    exit 2
}

fail() {
    echo "$*" >&2
    exit 1
}

# A path as the messages show it: relative to the repository root when it is inside it.
shown() {
    case $1 in
        "$ROOT"/*) printf '%s\n' "${1#"$ROOT"/}" ;;
        *) printf '%s\n' "$1" ;;
    esac
}

# The value of NAME in the repository's .env: a line NAME=value, optionally prefixed by "export ", the value
# optionally in single or double quotes. Nothing when there is none.
env_file_value() {
    [ -f "$ROOT/.env" ] || return 0
    tr -d '\r' < "$ROOT/.env" \
        | sed -n "s/^[[:space:]]*\(export[[:space:]][[:space:]]*\)\{0,1\}$1=//p" \
        | tail -n 1 \
        | sed -e 's/[[:space:]]*$//' -e 's/^"\(.*\)"$/\1/' -e "s/^'\(.*\)'\$/\1/"
}

# apksigner sign INPUT to OUTPUT (post-build-signing T15). On a terminal apksigner asks for the passphrase itself;
# otherwise it reads it from standard input. For PKCS12 the key password is the store password, which it tries first.
# SIGN_FLAGS is split into its words on purpose.
# shellcheck disable=SC2086
sign_apk() {
    if [ -t 0 ]; then
        "$tools/apksigner" sign --ks "$keystore" --ks-key-alias "$alias" $SIGN_FLAGS --out "$2" "$1"
    else
        "$tools/apksigner" sign --ks "$keystore" --ks-key-alias "$alias" --ks-pass stdin $SIGN_FLAGS --out "$2" "$1"
    fi
}
SIGN_FLAGS="--v1-signing-enabled false --v2-signing-enabled true --v3-signing-enabled true --v4-signing-enabled false
--alignment-preserved"

# 1. Arguments: [--insecure] [--phone], in this order, each at most once; either option excludes APK arguments.
mode=sign
option=false
if [ "${1:-}" = --insecure ]; then
    BUILD=insecure
    option=true
    shift
fi
if [ "${1:-}" = --phone ]; then
    mode=phone
    option=true
    shift
fi
for argument in "$@"; do
    case $argument in
        -*) usage ;;
    esac
done
[ "$option" = false ] || [ $# -eq 0 ] || usage
APK_DIR="$ROOT/app/build/outputs/apk/$BUILD"
if [ "$BUILD" = insecure ]; then TASK=assembleInsecure; else TASK=assembleDev; fi

# 2. Inputs. In build mode, the APK of output-metadata.json; it replaces the arguments.
if [ $# -eq 0 ]; then
    metadata="$APK_DIR/output-metadata.json"
    [ -f "$metadata" ] || fail "No $BUILD build in app/build/outputs/apk/$BUILD. Build one with ./gradlew $TASK" \
        "(with APPLICATION_ID set for a developer build)."
    names=$(sed -n 's/.*"outputFile": *"\([^"]*\)".*/\1/p' "$metadata")
    count=$(printf '%s\n' "$names" | sed '/^$/d' | wc -l | tr -d ' ')
    case $names in
        */* | "") count=0 ;;
    esac
    if [ "$count" -ne 1 ] || [ ! -f "$APK_DIR/$names" ]; then
        fail "app/build/outputs/apk/$BUILD/output-metadata.json does not name exactly one existing APK; build again with" \
            "./gradlew $TASK."
    fi
    # Stale signed outputs, older unsigned or key-less APKs and partial files, so exactly one installable APK is left.
    for stale in "$APK_DIR"/*.apk "$APK_DIR"/*.idsig; do
        [ -e "$stale" ] || continue
        [ "$(basename "$stale")" = "$names" ] && continue
        rm -f "$stale"
    done
    apk="$APK_DIR/$names"
    case $names in
        localhost.keltkey.*-logging.apk | localhost.keltkey.*-nolog.apk)
            if [ "$mode" = sign ]; then
                echo "Key-less build $(shown "$apk") is signed by Gradle; nothing to sign."
                exit 0
            fi
            echo "Key-less build $(shown "$apk"): nothing to sign."
            mode="$mode-keyless"
            ;;
        *-unsigned.apk) ;;
        *) fail "$(shown "$apk") is neither an unsigned developer build nor a key-less build." ;;
    esac
    set -- "$apk"
else
    for input in "$@"; do
        [ -f "$input" ] || fail "$input does not exist."
    done
fi

if [ "$mode" = phone ] || [ "$mode" = sign ]; then
    # 3. Variables and tools; needed only when something is signed.
    tools=$(find_build_tools) || exit 1
    keystore=${KELTKEY_DEV_KEYSTORE_FILE:-$(env_file_value KELTKEY_DEV_KEYSTORE_FILE)}
    alias=${KELTKEY_DEV_KEY_ALIAS:-$(env_file_value KELTKEY_DEV_KEY_ALIAS)}
    missing=""
    [ -n "$keystore" ] || missing="KELTKEY_DEV_KEYSTORE_FILE"
    [ -n "$alias" ] || missing="${missing:+$missing, }KELTKEY_DEV_KEY_ALIAS"
    [ -z "$missing" ] || fail "Not set: $missing. Set the keystore file and its alias in the environment or in .env" \
        "(see TECHNICAL.md, Dev and release builds)."
    [ -f "$keystore" ] || fail "KELTKEY_DEV_KEYSTORE_FILE names no file: $keystore"
    if [ ! -t 0 ] && [ $# -gt 1 ]; then
        fail "Signing several APKs needs a terminal for the passphrase; name one APK."
    fi

    # 4. Sign each input.
    for input in "$@"; do
        dir=$(dirname "$input")
        base=$(basename "$input")
        case $base in
            *-logging-unsigned.apk) variant=logging; id=${base%-logging-unsigned.apk} ;;
            *-nolog-unsigned.apk) variant=nolog; id=${base%-nolog-unsigned.apk} ;;
            *) id="" ;;
        esac
        if [ -z "$id" ] || ! printf '%s\n' "$id" | grep -Eqx '[A-Za-z][A-Za-z0-9_]*(\.[A-Za-z][A-Za-z0-9_]*)+'; then
            fail "$(shown "$input") is not named <app id>-logging-unsigned.apk or <app id>-nolog-unsigned.apk."
        fi
        package=$("$tools/aapt2" dump packagename "$input" 2>/dev/null | tr -d '\r' | head -n 1)
        [ -n "$package" ] || fail "aapt2 could not read the package name of $(shown "$input")."
        [ "$package" = "$id" ] || fail "$(shown "$input")'s package is $package, not $id."
        # insecure-build T16: an insecure developer build is checked against the dev build's list.
        case $id in
            *.dev.insecure) list_id=${id%.insecure} ;;
            *) list_id=$id ;;
        esac
        list="$ROOT/app/signing-certificates/$list_id/certificates.txt"
        [ -f "$list" ] || fail "app/signing-certificates/$list_id/certificates.txt does not exist."
        "$tools/zipalign" -c -P 16 -v 4 "$input" >/dev/null 2>&1 \
            || fail "$(shown "$input") is not aligned for 16 KB pages (zipalign -c -P 16 -v 4)."

        out="$dir/$id-$variant.apk"
        rm -f "$out" "$out.idsig"
        # An interrupted or failed run leaves no partial file; POSIX leaves open whether EXIT runs after a signal.
        trap 'rm -f "$out" "$out.idsig"' EXIT
        trap 'rm -f "$out" "$out.idsig"; exit 1' HUP INT TERM
        sign_apk "$input" "$out" || fail "apksigner could not sign $(shown "$input")."

        certs=$("$tools/apksigner" verify --print-certs "$out" 2>&1) \
            || fail "apksigner could not verify $(shown "$out")."
        digests=$(printf '%s\n' "$certs" \
            | sed -nE 's/^(Signer #[0-9]+|V[0-9.]+ Signer:) certificate SHA-256 digest: ([0-9a-f]{64})$/\2/p' | sort -u)
        signers=$(printf '%s\n' "$digests" | sed '/^$/d' | wc -l | tr -d ' ')
        [ "$signers" -eq 1 ] || fail "$(shown "$out") has $signers signing certificates; expected one."
        fingerprint=$(printf '%s' "$digests" | tr 'abcdef' 'ABCDEF' | sed -E 's/(..)/\1:/g; s/:$//')
        if ! sed -E 's/^[[:space:]]+//; s/[[:space:]]+$//' "$list" | grep -vE '^(#|$)' | grep -qxF "$fingerprint"; then
            fail "$id is signed with $fingerprint, which is not on app/signing-certificates/$list_id/certificates.txt."
        fi
        "$tools/zipalign" -c -P 16 -v 4 "$out" >/dev/null 2>&1 \
            || fail "$(shown "$out") is not aligned for 16 KB pages (zipalign -c -P 16 -v 4)."

        rm -f "$out.idsig"
        trap - EXIT HUP INT TERM
        echo "Signed $(shown "$out") with $fingerprint."
        apk=$out
    done
fi

# 5. Install.
case $mode in
    phone | phone-keyless)
        adb=$(find_adb) || exit 1
        "$adb" -d install -r "$apk" || fail "Installing $(shown "$apk") on the phone failed (adb -d install -r)."
        echo "Installed $(shown "$apk") on the phone."
        ;;
esac
exit 0
