#!/usr/bin/env bash
# The verification canary (dependency-verification M21, T19, design §5.6): builds a temporary copy of the checked-out
# commit in which every SHA-256 of the Android Gradle plugin's jar is wrong, and succeeds only when that build fails
# with Gradle's dependency verification error for that jar. It changes nothing in the checked-out tree: the copy comes
# from git archive and lives in a temporary folder, which is removed at the end.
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

# 3. The wrong checksum: 64 zeros for every jar of com.android.tools.build:gradle; every other line stays.
metadata="$work/tree/gradle/verification-metadata.xml"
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
    "(com.android.tools.build:gradle) in gradle/verification-metadata.xml."
  exit 1
fi

# 4. The build.
status=0
(cd "$work/tree" && ./gradlew --no-daemon help) > "$work/gradle.log" 2>&1 || status=$?
echo "::group::Gradle output of the canary build"
cat "$work/gradle.log"
echo "::endgroup::"

# 5. The result.
if [ "$status" -eq 0 ]; then
  echo "::error::The verification canary failed: a build with a wrong checksum of the Android Gradle plugin passed," \
    "so Gradle does not verify dependencies."
  exit 1
fi
if grep -qF 'Dependency verification failed' "$work/gradle.log" \
  && grep -qF '(com.android.tools.build:gradle:' "$work/gradle.log"; then
  echo "::notice::The verification canary passed: Gradle refused a wrong checksum of the Android Gradle plugin."
  # setup-gradle's build table lists the canary's `help` build as failed; that failure is the expected result.
  if [ -n "${GITHUB_STEP_SUMMARY:-}" ]; then
    echo "Verification canary: the \`help\` build marked as failed in the Gradle build table is expected." \
      "It used a deliberately wrong checksum, and Gradle refused it, so dependency verification works." \
      >> "$GITHUB_STEP_SUMMARY"
  fi
  exit 0
fi
echo "::error::The verification canary failed: the build with a wrong checksum failed for another reason. See the" \
  "Gradle output above."
exit 1
