# Shared Android SDK lookup of docs/scripts/sign-dev-apk.sh and docs/scripts/emulator-tee-bypass.sh
# (post-build-signing T9, T12). Sourced, not run: the caller sets ROOT to the repository root. Each function prints
# its result on standard output, or prints why it failed on standard error and returns 1.
#
# The SDK is looked for in $ANDROID_HOME, then under sdk.dir of local.properties, then in ~/Library/Android/sdk
# (macOS) and ~/Android/Sdk (Linux).

# The build-tools version that signs a developer build; CI uses the same (BUILD_TOOLS_VERSION in build-apk.yml).
SDK_BUILD_TOOLS_VERSION=37.0.0

# sdk.dir of local.properties, or nothing.
sdk_dir_property() {
    if [ -f "$ROOT/local.properties" ]; then
        sed -n 's/^[[:space:]]*sdk\.dir[[:space:]]*[=:][[:space:]]*//p' "$ROOT/local.properties" | tail -n 1
    fi
}

# The SDK folders to look in, one per line, in the order of the header.
sdk_candidates() {
    sdk_dir=$(sdk_dir_property)
    for candidate in "${ANDROID_HOME:-}" "$sdk_dir" "${HOME:-}/Library/Android/sdk" "${HOME:-}/Android/Sdk"; do
        [ -n "$candidate" ] && printf '%s\n' "$candidate"
    done
    return 0
}

# The first existing SDK folder.
find_sdk() {
    sdk_candidates | while IFS= read -r candidate; do
        if [ -d "$candidate" ]; then
            printf '%s\n' "$candidate"
            break
        fi
    done | grep . && return 0
    # shellcheck disable=SC2088
    echo "Android SDK not found. Looked in \$ANDROID_HOME (${ANDROID_HOME:-unset}), in sdk.dir of" \
        "$ROOT/local.properties ($(sdk_dir_property | grep . || echo not set)), in ~/Library/Android/sdk and in" \
        "~/Android/Sdk. Install the Android SDK or set ANDROID_HOME." >&2
    return 1
}

# The adb binary: platform-tools/adb of the first SDK folder that has one, then adb on PATH.
find_adb() {
    found=$(sdk_candidates | while IFS= read -r candidate; do
        if [ -f "$candidate/platform-tools/adb" ] && [ -x "$candidate/platform-tools/adb" ]; then
            printf '%s\n' "$candidate/platform-tools/adb"
            break
        fi
    done)
    if [ -n "$found" ]; then
        printf '%s\n' "$found"
        return 0
    fi
    if command -v adb >/dev/null 2>&1; then
        command -v adb
        return 0
    fi
    echo "adb not found. Looked in \$ANDROID_HOME/platform-tools (ANDROID_HOME=${ANDROID_HOME:-unset}), in sdk.dir of" \
        "$ROOT/local.properties ($(sdk_dir_property | grep . || echo not set)), in ~/Library/Android/sdk/platform-tools," \
        "in ~/Android/Sdk/platform-tools and on PATH. Install the Android SDK platform tools or set ANDROID_HOME." >&2
    return 1
}

# The SDK's build-tools/37.0.0 folder, with apksigner, zipalign and aapt2.
find_build_tools() {
    sdk=$(find_sdk) || return 1
    tools="$sdk/build-tools/$SDK_BUILD_TOOLS_VERSION"
    for tool in apksigner zipalign aapt2; do
        if [ ! -f "$tools/$tool" ] || [ ! -x "$tools/$tool" ]; then
            echo "build-tools $SDK_BUILD_TOOLS_VERSION not found in $sdk. Install it:" \
                "sdkmanager \"build-tools;$SDK_BUILD_TOOLS_VERSION\"" >&2
            return 1
        fi
    done
    printf '%s\n' "$tools"
}
