#!/usr/bin/env bash
# The verification canary (dependency-verification M21, T19, design §5.6; test-app-verification M1, T2): builds a
# temporary copy of the checked-out commit in which every SHA-256 of the Android Gradle plugin's jar is wrong, in the
# app's gradle/verification-metadata.xml and in each test app's tools/test-apps/‹app›/gradle/verification-metadata.xml,
# and succeeds only when each of the three builds fails with Gradle's dependency verification error for that jar. It
# changes nothing in the checked-out tree: the copy comes from git archive and lives in a temporary folder, which is
# removed at the end.
#
# Usage: .github/workflows/build-apk/verification-canary.sh (no arguments). Input: RUNNER_TEMP (optional; otherwise TMPDIR or
# /tmp). Runs on Linux and macOS.
set -euo pipefail
export LC_ALL=C

if [ "$#" -ne 0 ]; then
  echo "usage: .github/workflows/build-apk/verification-canary.sh"
  exit 2
fi

# 1. The repository root and the work folder.
cd "$(git -C "$(dirname "$0")" rev-parse --show-toplevel)"
work="$(mktemp -d "${RUNNER_TEMP:-${TMPDIR:-/tmp}}/verification-canary.XXXXXX")"
trap 'rm -rf "$work"' EXIT

# 2. The copy: the checked-out commit.
mkdir "$work/tree"
git archive --format=tar HEAD | tar -xf - -C "$work/tree"

# The builds: the project folder relative to the copy's root ("." for the app's build).
builds=". tools/test-apps/probe tools/test-apps/slot-occupier"
label() { if [ "$1" = . ]; then printf 'the app'; else printf '%s' "$1"; fi; }
metadata_path() { if [ "$1" = . ]; then printf 'gradle/verification-metadata.xml'; else printf '%s/gradle/verification-metadata.xml' "$1"; fi; }

# 3. The wrong checksum: 64 zeros for every jar of com.android.tools.build:gradle in each build's file; every other
# line stays.
for build in $builds; do
  metadata="$work/tree/$(metadata_path "$build")"
  count=0
  if [ -f "$metadata" ]; then
    awk -v zeros=0000000000000000000000000000000000000000000000000000000000000000 -v countfile="$work/count" '
      /^[ \t]*<component group="com\.android\.tools\.build" name="gradle" version="[^"]*">$/ { component = 1 }
      /^[ \t]*<\/component>$/ { component = 0 }
      component && /^[ \t]*<artifact name="gradle-[^"]*\.jar">$/ { jar = 1 }
      /^[ \t]*<\/artifact>$/ { jar = 0 }
      component && jar && /^[ \t]*<sha256 value="[0-9a-f]*"/ {
        sub(/value="[0-9a-f]*"/, "value=\"" zeros "\""); n++
      }
      { print }
      END { print n + 0 > countfile }
    ' "$metadata" > "$work/metadata.xml"
    mv "$work/metadata.xml" "$metadata"
    count="$(cat "$work/count")"
  fi
  if [ "$count" -eq 0 ]; then
    echo "::error::The verification canary found no SHA-256 of the Android Gradle plugin's jar" \
      "(com.android.tools.build:gradle) in $(metadata_path "$build")."
    exit 1
  fi
done

# 4. and 5. The build of each, and its result.
failed=0
for build in $builds; do
  status=0
  (cd "$work/tree" && ./gradlew --no-daemon -p "$build" help) > "$work/gradle.log" 2>&1 || status=$?
  echo "::group::Gradle output of the canary build of $(label "$build")"
  cat "$work/gradle.log"
  echo "::endgroup::"
  if [ "$status" -eq 0 ]; then
    echo "::error::The verification canary failed for $(label "$build"): a build with a wrong checksum of the Android" \
      "Gradle plugin passed, so Gradle does not verify dependencies."
    failed=1
  elif grep -qF 'Dependency verification failed' "$work/gradle.log" \
    && grep -qF '(com.android.tools.build:gradle:' "$work/gradle.log"; then
    echo "The verification canary build of $(label "$build") failed as required: Gradle refused the wrong checksum."
  else
    echo "::error::The verification canary failed for $(label "$build"): the build with a wrong checksum failed for" \
      "another reason. See the Gradle output above."
    failed=1
  fi
done
if [ "$failed" -ne 0 ]; then
  exit 1
fi

echo "::notice::The verification canary passed: Gradle refused a wrong checksum of the Android Gradle plugin in the" \
  "app's build and in both test apps."
# setup-gradle's build table lists the canary's `help` builds as failed; that failure is the expected result.
if [ -n "${GITHUB_STEP_SUMMARY:-}" ]; then
  echo "Verification canary: the three \`help\` builds marked as failed in the Gradle build table are expected." \
    "They used a deliberately wrong checksum, and Gradle refused it, so dependency verification works." \
    >> "$GITHUB_STEP_SUMMARY"
fi
