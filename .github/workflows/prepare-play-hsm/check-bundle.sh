#!/usr/bin/env bash
# Checks that the release bundle carries the app id and the version the job version computed (play-release-build
# T8, R3.7), in the job build of prepare-play-hsm.yml after bundleRelease: the copy of
# .github/workflows/prepare-play/check-bundle.sh (cloud-hsm-signing T3). Run from the repository root.
# Inputs: APPLICATION_ID, RELEASE_VERSION_CODE, RELEASE_VERSION_NAME, ANDROID_HOME, BUILD_TOOLS_VERSION and
# GITHUB_STEP_SUMMARY. aapt2 does not read a bundle, but it reads a zip of the bundle's
# base/manifest/AndroidManifest.xml and base/resources.pb as a proto-format APK.
set -euo pipefail

aapt2="$ANDROID_HOME/build-tools/$BUILD_TOOLS_VERSION/aapt2"
bundle=app/build/outputs/bundle/release/app-release.aab

fail() {
  echo "::error::$1"
  exit 1
}

[ -f "$bundle" ] || fail "$bundle is missing."
tmp="$(mktemp -d)"
trap 'rm -rf "$tmp"' EXIT

unzip -q "$bundle" base/manifest/AndroidManifest.xml base/resources.pb -d "$tmp" ||
  fail "app-release.aab has no base/manifest/AndroidManifest.xml or base/resources.pb."
mv "$tmp/base/manifest/AndroidManifest.xml" "$tmp/base/resources.pb" "$tmp/"
(cd "$tmp" && zip -q -X manifest.zip AndroidManifest.xml resources.pb)

# aapt2's own stderr stays in the log.
badging="$("$aapt2" dump badging "$tmp/manifest.zip")" || fail "aapt2 could not read the bundle's manifest."
line="${badging%%$'\n'*}"
case "$line" in
  "package: "*) ;;
  *) fail "aapt2 could not read the bundle's manifest." ;;
esac
package="$(sed -n "s/^package: name='\([^']*\)'.*/\1/p" <<<"$line")"
code="$(sed -n "s/.* versionCode='\([^']*\)'.*/\1/p" <<<"$line")"
name="$(sed -n "s/.* versionName='\([^']*\)'.*/\1/p" <<<"$line")"

[ "$package" = "$APPLICATION_ID" ] || fail "The bundle's package is $package, not $APPLICATION_ID."
[ "$code" = "$RELEASE_VERSION_CODE" ] || fail "The bundle's versionCode is $code, not $RELEASE_VERSION_CODE."
[ "$name" = "$RELEASE_VERSION_NAME" ] || fail "The bundle's versionName is $name, not $RELEASE_VERSION_NAME."

cat >> "$GITHUB_STEP_SUMMARY" <<EOF
### Release bundle
| | |
|---|---|
| Package | \`$package\` |
| versionCode | $code |
| versionName | \`$name\` |
EOF
echo "The bundle is $package, versionCode $code, versionName $name."
