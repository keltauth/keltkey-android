#!/bin/sh
# Tests docs/scripts/sign-dev-apk.sh (post-build-signing T10, design §10.3; insecure-build T14, §11) with stub
# apksigner, zipalign, aapt2 and adb in a temporary SDK and a temporary repository layout. No real key, keystore or
# APK is used. Run from anywhere: docs/scripts/sign-dev-apk-test.sh. Exit status: 0 all passed, 1 a case failed.
set -eu

SOURCE=$(cd "$(dirname "$0")" && pwd -P)
TMP=$(mktemp -d)
trap 'rm -rf "$TMP"' EXIT HUP INT TERM

REPO="$TMP/repo"
SDK="$TMP/sdk"
NO_TOOLS_SDK="$TMP/sdk-without-build-tools"
LOG="$TMP/log"
BEHAVE="$TMP/behave"
APK_DIR="$REPO/app/build/outputs/apk/dev"
INSECURE_DIR="$REPO/app/build/outputs/apk/insecure"
PASS="$TMP/passphrase"
OUT="$TMP/stdout"
ERR="$TMP/stderr"
SECRET=pw-Never-In-Arguments-4711

LISTED=19:DB:C6:2D:88:8A:C7:A2:FE:DD:DF:D7:9B:5E:78:BC:89:79:03:E2:E6:C5:A8:4D:AB:2D:5D:44:7E:07:78:6A
LISTED_HEX=19dbc62d888ac7a2fedddfd79b5e78bc897903e2e6c5a84dab2d5d447e07786a
OTHER=2A:56:D0:7E:00:11:22:33:44:55:66:77:88:99:AA:BB:CC:DD:EE:FF:00:11:22:33:44:55:66:77:88:99:AA:BB
OTHER_HEX=2a56d07e00112233445566778899aabbccddeeff00112233445566778899aabb

mkdir -p "$REPO/docs/scripts" "$REPO/app/signing-certificates/x.y.dev" "$REPO/app/signing-certificates/a.b.dev" \
    "$SDK/build-tools/37.0.0" "$SDK/platform-tools" "$NO_TOOLS_SDK/platform-tools" "$LOG" "$BEHAVE" "$TMP/home"
cp "$SOURCE/sign-dev-apk.sh" "$SOURCE/sdk-tools.sh" "$REPO/docs/scripts/"
printf '# test list\n\n  %s  \n' "$LISTED" > "$REPO/app/signing-certificates/x.y.dev/certificates.txt"
printf '%s\n' "$LISTED" > "$REPO/app/signing-certificates/a.b.dev/certificates.txt"
printf '%s\n' "$SECRET" > "$PASS"
: > "$TMP/key.jks"

# The stubs log their arguments, one call per line, and read their behaviour from files in $BEHAVE.
cat > "$SDK/build-tools/37.0.0/apksigner" <<EOF
#!/bin/sh
echo "\$*" >> "$LOG/apksigner"
case \$1 in
    sign)
        out=""; input=""; pass_stdin=false
        while [ \$# -gt 0 ]; do
            case \$1 in
                --out) out=\$2; shift ;;
                --ks-pass) [ "\$2" = stdin ] && pass_stdin=true; shift ;;
                --ks | --ks-key-alias | --v1-signing-enabled | --v2-signing-enabled | --v3-signing-enabled \\
                    | --v4-signing-enabled) shift ;;
                --alignment-preserved | sign) ;;
                *) input=\$1 ;;
            esac
            shift
        done
        if [ "\$pass_stdin" = true ]; then read -r passphrase || true; fi
        if [ -f "$BEHAVE/interrupt" ]; then
            echo partial > "\$out"; echo partial > "\$out.idsig"
            kill -TERM \$PPID
            sleep 1
            exit 1
        fi
        [ -f "$BEHAVE/sign-fails" ] && exit 1
        cp "\$input" "\$out"
        ;;
    verify)
        n=0
        while IFS= read -r digest; do
            n=\$((n + 1))
            echo "Signer #\$n certificate DN: CN=Test \$n, O=Example"
            echo "Signer #\$n certificate SHA-256 digest: \$digest"
            echo "Signer #\$n certificate SHA-1 digest: 0000000000000000000000000000000000000000"
        done < "$BEHAVE/digests"
        ;;
esac
EOF
cat > "$SDK/build-tools/37.0.0/zipalign" <<EOF
#!/bin/sh
echo "\$*" >> "$LOG/zipalign"
for last in "\$@"; do :; done
case \$last in
    *-unsigned.apk) [ ! -f "$BEHAVE/misaligned-input" ] ;;
    *) [ ! -f "$BEHAVE/misaligned-output" ] ;;
esac
EOF
cat > "$SDK/build-tools/37.0.0/aapt2" <<EOF
#!/bin/sh
echo "\$*" >> "$LOG/aapt2"
if [ -f "$BEHAVE/package" ]; then cat "$BEHAVE/package"; exit 0; fi
base=\$(basename "\$3")
base=\${base%-logging-unsigned.apk}
echo "\${base%-nolog-unsigned.apk}"
EOF
cat > "$SDK/platform-tools/adb" <<EOF
#!/bin/sh
echo "\$*" >> "$LOG/adb"
EOF
cp "$SDK/platform-tools/adb" "$NO_TOOLS_SDK/platform-tools/adb"
chmod +x "$REPO/docs/scripts/"*.sh "$SDK/build-tools/37.0.0/"* "$SDK/platform-tools/adb" "$NO_TOOLS_SDK/platform-tools/adb"

failures=0
cases=0
name=""

bad() {
    echo "FAIL [$name]: $*" >&2
    failures=$((failures + 1))
}

# No case passes the passphrase on to a command line: checked on the logs of each case.
check_secret() {
    if grep -rqF -- "$SECRET" "$LOG" 2>/dev/null; then bad "the passphrase reached a stub's arguments"; fi
}

# A fresh case: no build output, no logs, no behaviour files, no .env.
start() {
    [ -z "$name" ] || check_secret
    name=$1
    cases=$((cases + 1))
    rm -rf "$REPO/app/build" "$REPO/.env" "${LOG:?}"/* "${BEHAVE:?}"/*
    mkdir -p "$APK_DIR" "$INSECURE_DIR"
    METADATA_DIR=$APK_DIR
    printf '%s\n' "$LISTED_HEX" > "$BEHAVE/digests"
}

# output-metadata.json in AGP's format in $METADATA_DIR (the dev build's folder unless a case sets the insecure one),
# naming each argument (and creating it unless --no-files comes first).
metadata() {
    create=true
    if [ "$1" = --no-files ]; then create=false; shift; fi
    {
        echo '{'
        echo '  "version": 3,'
        echo '  "artifactType": { "type": "APK", "kind": "Directory" },'
        echo '  "applicationId": "x.y.dev",'
        echo '  "variantName": "dev",'
        echo '  "elements": ['
        separator=""
        for file in "$@"; do
            printf '%s    {\n      "type": "SINGLE",\n      "filters": [],\n      "attributes": [],\n' "$separator"
            printf '      "versionCode": 2,\n      "versionName": "0.1.0",\n      "outputFile": "%s"\n    }' "$file"
            separator=",
"
            if [ "$create" = true ]; then echo apk > "$METADATA_DIR/$file"; fi
        done
        echo
        echo '  ],'
        echo '  "elementType": "File"'
        echo '}'
    } > "$METADATA_DIR/output-metadata.json"
}

# Runs the helper in the repository with a clean environment and standard input from $PASS (not a terminal).
# SDK=... and NAME=value arguments before -- go into the environment.
run() {
    sdk=$SDK
    set -- KELTKEY_DEV_KEYSTORE_FILE="$TMP/key.jks" KELTKEY_DEV_KEY_ALIAS=keltkey-dev "$@"
    vars=""
    while [ $# -gt 0 ] && [ "$1" != -- ]; do
        case $1 in
            SDK=*) sdk=${1#SDK=} ;;
            *) vars="$vars
$1" ;;
        esac
        shift
    done
    [ $# -gt 0 ] && shift
    if (
        cd "$REPO"
        IFS='
'
        # shellcheck disable=SC2086
        exec env -i PATH="$PATH" HOME="$TMP/home" ANDROID_HOME="$sdk" $vars docs/scripts/sign-dev-apk.sh "$@"
    ) < "$PASS" > "$OUT" 2> "$ERR"; then
        status=0
    else
        status=$?
    fi
}

expect_status() { [ "$status" -eq "$1" ] || bad "exit $status, expected $1; stderr: $(cat "$ERR")"; }
expect_out() { grep -qF -- "$1" "$OUT" || bad "stdout lacks \"$1\"; stdout: $(cat "$OUT")"; }
expect_err() { grep -qF -- "$1" "$ERR" || bad "stderr lacks \"$1\"; stderr: $(cat "$ERR")"; }
expect_file() { [ -f "$1" ] || bad "missing $1"; }
expect_no_file() { [ ! -e "$1" ] || bad "$1 should not exist"; }
expect_log() { grep -qF -- "$2" "$LOG/$1" 2>/dev/null || bad "$1 was not called with \"$2\""; }
expect_no_call() { [ ! -s "$LOG/$1" ] || bad "$1 should not be called: $(cat "$LOG/$1")"; }
expect_no_sign() { ! grep -q '^sign' "$LOG/apksigner" 2>/dev/null || bad "apksigner sign should not be called"; }

UNSIGNED=x.y.dev-logging-unsigned.apk
SIGNED="$APK_DIR/x.y.dev-logging.apk"

# --- Signing and its checks ---
start "listed signer"
metadata "$UNSIGNED"
run --
expect_status 0
expect_file "$SIGNED"
expect_out "Signed app/build/outputs/apk/dev/x.y.dev-logging.apk with $LISTED."
expect_log apksigner "--ks $TMP/key.jks --ks-key-alias keltkey-dev --ks-pass stdin --v1-signing-enabled false --v2-signing-enabled true --v3-signing-enabled true --v4-signing-enabled false --alignment-preserved --out $SIGNED $APK_DIR/$UNSIGNED"
expect_log zipalign "-c -P 16 -v 4 $APK_DIR/$UNSIGNED"
expect_log zipalign "-c -P 16 -v 4 $SIGNED"
expect_log aapt2 "dump packagename $APK_DIR/$UNSIGNED"
expect_file "$APK_DIR/$UNSIGNED"

start "unlisted signer"
metadata "$UNSIGNED"
printf '%s\n' "$OTHER_HEX" > "$BEHAVE/digests"
run --
expect_status 1
expect_no_file "$SIGNED"
expect_err "x.y.dev is signed with $OTHER, which is not on app/signing-certificates/x.y.dev/certificates.txt."

start "two signers"
metadata "$UNSIGNED"
printf '%s\n%s\n' "$LISTED_HEX" "$OTHER_HEX" > "$BEHAVE/digests"
run --
expect_status 1
expect_no_file "$SIGNED"
expect_err "app/build/outputs/apk/dev/x.y.dev-logging.apk has 2 signing certificates; expected one."

start "misaligned input"
metadata "$UNSIGNED"
: > "$BEHAVE/misaligned-input"
run --
expect_status 1
expect_no_sign
expect_no_file "$SIGNED"
expect_err "app/build/outputs/apk/dev/$UNSIGNED is not aligned for 16 KB pages (zipalign -c -P 16 -v 4)."

start "misaligned output"
metadata "$UNSIGNED"
: > "$BEHAVE/misaligned-output"
run --
expect_status 1
expect_no_file "$SIGNED"
expect_err "app/build/outputs/apk/dev/x.y.dev-logging.apk is not aligned for 16 KB pages (zipalign -c -P 16 -v 4)."

start "failed apksigner sign"
metadata "$UNSIGNED"
: > "$BEHAVE/sign-fails"
run --
expect_status 1
expect_no_file "$SIGNED"
expect_err "apksigner could not sign app/build/outputs/apk/dev/$UNSIGNED."

start "interrupted signing"
metadata "$UNSIGNED"
: > "$BEHAVE/interrupt"
run --
expect_status 1
expect_no_file "$SIGNED"
expect_no_file "$SIGNED.idsig"

# --- The input of output-metadata.json and stale files ---
start "only the APK of output-metadata.json"
metadata x.y.dev-nolog-unsigned.apk
echo stale > "$APK_DIR/a.b.dev-logging-unsigned.apk"
echo stale > "$APK_DIR/x.y.dev-logging.apk"
echo stale > "$APK_DIR/x.y.dev-logging.apk.idsig"
echo stale > "$APK_DIR/x.y.dev-nolog.apk.idsig"
run --
expect_status 0
expect_file "$APK_DIR/x.y.dev-nolog.apk"
expect_no_file "$APK_DIR/a.b.dev-logging-unsigned.apk"
expect_no_file "$APK_DIR/x.y.dev-logging.apk"
expect_no_file "$APK_DIR/x.y.dev-logging.apk.idsig"
expect_no_file "$APK_DIR/x.y.dev-nolog.apk.idsig"
[ "$(grep -c '^sign' "$LOG/apksigner")" -eq 1 ] || bad "apksigner sign called more than once"
expect_log apksigner "--out $APK_DIR/x.y.dev-nolog.apk $APK_DIR/x.y.dev-nolog-unsigned.apk"

start "key-less build without an option"
metadata localhost.keltkey.k1a2b3c4-logging.apk
run --
expect_status 0
expect_out "Key-less build app/build/outputs/apk/dev/localhost.keltkey.k1a2b3c4-logging.apk is signed by Gradle; nothing to sign."
expect_no_call apksigner

start "key-less build with --phone and stale files"
metadata localhost.keltkey.k1a2b3c4-logging.apk
echo stale > "$APK_DIR/x.y.dev-logging.apk"
run -- --phone
expect_status 0
expect_no_file "$APK_DIR/x.y.dev-logging.apk"
expect_file "$APK_DIR/localhost.keltkey.k1a2b3c4-logging.apk"
expect_no_call apksigner
expect_log adb "-d install -r $APK_DIR/localhost.keltkey.k1a2b3c4-logging.apk"
expect_out "Key-less build app/build/outputs/apk/dev/localhost.keltkey.k1a2b3c4-logging.apk: nothing to sign."

start "key-less build with --phone"
metadata localhost.keltkey.k1a2b3c4-logging.apk
run SDK="$NO_TOOLS_SDK" -- --phone
expect_status 0
expect_no_call apksigner
expect_log adb "-d install -r $APK_DIR/localhost.keltkey.k1a2b3c4-logging.apk"

start "developer build, no build-tools"
metadata "$UNSIGNED"
run SDK="$NO_TOOLS_SDK" --
expect_status 1
expect_err "build-tools 37.0.0 not found in $NO_TOOLS_SDK. Install it: sdkmanager \"build-tools;37.0.0\""

# --- Inputs that fail ---
start "no output-metadata.json"
run --
expect_status 1
expect_err "No dev build in app/build/outputs/apk/dev. Build one with ./gradlew assembleDev (with APPLICATION_ID set for a developer build)."

start "output-metadata.json naming two APKs"
metadata x.y.dev-logging-unsigned.apk x.y.dev-nolog-unsigned.apk
run --
expect_status 1
expect_err "app/build/outputs/apk/dev/output-metadata.json does not name exactly one existing APK; build again with ./gradlew assembleDev."

start "output-metadata.json naming a missing file"
metadata --no-files "$UNSIGNED"
run --
expect_status 1
expect_err "does not name exactly one existing APK"

start "neither unsigned nor key-less"
metadata x.y.dev-logging.apk
run --
expect_status 1
expect_err "app/build/outputs/apk/dev/x.y.dev-logging.apk is neither an unsigned developer build nor a key-less build."

start "package mismatch"
metadata "$UNSIGNED"
echo other.package > "$BEHAVE/package"
run --
expect_status 1
expect_no_sign
expect_err "app/build/outputs/apk/dev/$UNSIGNED's package is other.package, not x.y.dev."

start "bad file name"
echo apk > "$TMP/x.y.dev-debug.apk"
run -- "$TMP/x.y.dev-debug.apk"
expect_status 1
expect_err "is not named <app id>-logging-unsigned.apk or <app id>-nolog-unsigned.apk."

start "missing list"
echo apk > "$TMP/z.w.dev-logging-unsigned.apk"
run -- "$TMP/z.w.dev-logging-unsigned.apk"
expect_status 1
expect_no_sign
expect_err "app/signing-certificates/z.w.dev/certificates.txt does not exist."

start "missing variable"
metadata "$UNSIGNED"
run KELTKEY_DEV_KEY_ALIAS= KELTKEY_DEV_KEYSTORE_FILE= --
expect_status 1
expect_err "Not set: KELTKEY_DEV_KEYSTORE_FILE, KELTKEY_DEV_KEY_ALIAS."
expect_no_sign

start "keystore file missing"
metadata "$UNSIGNED"
run KELTKEY_DEV_KEYSTORE_FILE="$TMP/none.jks" --
expect_status 1
expect_err "KELTKEY_DEV_KEYSTORE_FILE names no file: $TMP/none.jks"

start "two APK arguments without a terminal"
echo apk > "$TMP/x.y.dev-logging-unsigned.apk"
echo apk > "$TMP/x.y.dev-nolog-unsigned.apk"
run -- "$TMP/x.y.dev-logging-unsigned.apk" "$TMP/x.y.dev-nolog-unsigned.apk"
expect_status 1
expect_err "Signing several APKs needs a terminal for the passphrase; name one APK."
expect_no_sign

start "unknown option"
run -- --install
expect_status 2

start "--emulator is a usage error"
run -- --emulator set
expect_status 2
expect_no_call apksigner
expect_no_call adb

start "--phone with an APK argument"
run -- --phone "$TMP/x.y.dev-logging-unsigned.apk"
expect_status 2

start "--insecure with an APK argument"
run -- --insecure "$TMP/x.y.dev.insecure-logging-unsigned.apk"
expect_status 2

start "--phone before --insecure"
run -- --phone --insecure
expect_status 2

# --- The insecure build (insecure-build T14, T16) ---
start "--insecure, developer build"
METADATA_DIR=$INSECURE_DIR
metadata x.y.dev.insecure-logging-unsigned.apk
echo stale > "$INSECURE_DIR/x.y.dev.insecure-logging.apk.idsig"
run -- --insecure
expect_status 0
expect_file "$INSECURE_DIR/x.y.dev.insecure-logging.apk"
expect_no_file "$INSECURE_DIR/x.y.dev.insecure-logging.apk.idsig"
expect_out "Signed app/build/outputs/apk/insecure/x.y.dev.insecure-logging.apk with $LISTED."
expect_log aapt2 "dump packagename $INSECURE_DIR/x.y.dev.insecure-logging-unsigned.apk"

start "--insecure, unlisted signer"
METADATA_DIR=$INSECURE_DIR
metadata x.y.dev.insecure-logging-unsigned.apk
printf '%s\n' "$OTHER_HEX" > "$BEHAVE/digests"
run -- --insecure
expect_status 1
expect_no_file "$INSECURE_DIR/x.y.dev.insecure-logging.apk"
expect_err "x.y.dev.insecure is signed with $OTHER, which is not on app/signing-certificates/x.y.dev/certificates.txt."

start "--insecure, key-less build"
METADATA_DIR=$INSECURE_DIR
metadata localhost.keltkey.k1a2b3c4.insecure-logging.apk
run SDK="$NO_TOOLS_SDK" -- --insecure
expect_status 0
expect_out "Key-less build app/build/outputs/apk/insecure/localhost.keltkey.k1a2b3c4.insecure-logging.apk is signed by Gradle; nothing to sign."
expect_no_call apksigner

start "--insecure --phone, key-less build"
METADATA_DIR=$INSECURE_DIR
metadata localhost.keltkey.k1a2b3c4.insecure-logging.apk
run SDK="$NO_TOOLS_SDK" -- --insecure --phone
expect_status 0
expect_no_call apksigner
expect_log adb "-d install -r $INSECURE_DIR/localhost.keltkey.k1a2b3c4.insecure-logging.apk"

start "--insecure --phone, developer build"
METADATA_DIR=$INSECURE_DIR
metadata x.y.dev.insecure-logging-unsigned.apk
run -- --insecure --phone
expect_status 0
expect_log adb "-d install -r $INSECURE_DIR/x.y.dev.insecure-logging.apk"

start "--insecure without an insecure build"
metadata "$UNSIGNED"
run -- --insecure
expect_status 1
expect_no_sign
expect_err "No insecure build in app/build/outputs/apk/insecure. Build one with ./gradlew assembleInsecure (with APPLICATION_ID set for a developer build)."

start "--insecure, output-metadata.json naming two APKs"
METADATA_DIR=$INSECURE_DIR
metadata x.y.dev.insecure-logging-unsigned.apk a.b.dev.insecure-logging-unsigned.apk
run -- --insecure
expect_status 1
expect_err "app/build/outputs/apk/insecure/output-metadata.json does not name exactly one existing APK; build again with ./gradlew assembleInsecure."

start "named insecure APK without --insecure"
echo apk > "$TMP/a.b.dev.insecure-logging-unsigned.apk"
run -- "$TMP/a.b.dev.insecure-logging-unsigned.apk"
expect_status 0
expect_file "$TMP/a.b.dev.insecure-logging.apk"
expect_out "Signed $TMP/a.b.dev.insecure-logging.apk with $LISTED."
rm -f "$TMP/a.b.dev.insecure-logging.apk"

start "named insecure APK, missing dev list"
echo apk > "$TMP/z.w.dev.insecure-logging-unsigned.apk"
run -- "$TMP/z.w.dev.insecure-logging-unsigned.apk"
expect_status 1
expect_no_sign
expect_err "app/signing-certificates/z.w.dev/certificates.txt does not exist."

# --- File mode, .env and --phone ---
start "file mode"
echo apk > "$TMP/x.y.dev-nolog-unsigned.apk"
echo stale > "$TMP/x.y.dev-nolog.apk.idsig"
run -- "$TMP/x.y.dev-nolog-unsigned.apk"
expect_status 0
expect_file "$TMP/x.y.dev-nolog.apk"
expect_no_file "$TMP/x.y.dev-nolog.apk.idsig"
expect_out "Signed $TMP/x.y.dev-nolog.apk with $LISTED."
rm -f "$TMP/x.y.dev-nolog.apk"

start "variables from .env"
metadata "$UNSIGNED"
printf 'APPLICATION_ID=x.y\nexport KELTKEY_DEV_KEYSTORE_FILE="%s"\r\nKELTKEY_DEV_KEY_ALIAS='"'"'alias from env file'"'"'\n' \
    "$TMP/key.jks" > "$REPO/.env"
run KELTKEY_DEV_KEY_ALIAS= KELTKEY_DEV_KEYSTORE_FILE= --
expect_status 0
expect_log apksigner "--ks $TMP/key.jks --ks-key-alias alias from env file"

start "the environment wins over .env"
metadata "$UNSIGNED"
printf 'KELTKEY_DEV_KEY_ALIAS=from-file\nKELTKEY_DEV_KEYSTORE_FILE=/nowhere.jks\n' > "$REPO/.env"
run KELTKEY_DEV_KEY_ALIAS=from-environment --
expect_status 0
expect_log apksigner "--ks $TMP/key.jks --ks-key-alias from-environment"

start "--phone"
metadata "$UNSIGNED"
run -- --phone
expect_status 0
expect_log adb "-d install -r $SIGNED"

start "--phone after an unlisted signer"
metadata "$UNSIGNED"
printf '%s\n' "$OTHER_HEX" > "$BEHAVE/digests"
run -- --phone
expect_status 1
expect_no_file "$SIGNED"
expect_no_call adb

check_secret

if [ "$failures" -gt 0 ]; then
    echo "sign-dev-apk-test: $failures failure(s) in $cases cases." >&2
    exit 1
fi
echo "sign-dev-apk-test: all $cases cases passed."
