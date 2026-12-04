#!/usr/bin/env bash
# The build-system change steps of the job build in build-apk.yml (verification-in-build-apk M1, M15, T1, T3).
#
# Usage: .github/workflows/build-apk/build-system-change.sh mode|compare
#
# mode: decides how build builds. On a pull request it lists the files that differ between the checked-out merge
#   commit and its first parent and writes build-system-changed (true|false) and mode (normal, strict, write) to
#   GITHUB_OUTPUT: normal without a build-system change, write for a Dependabot pull request with one, strict for every
#   other pull request with one. Every other event is normal, without a git call.
# compare: compares gradle/verification-metadata.xml of the working tree (NEW) with the file of the base commit HEAD^1
#   (OLD), with the base commit's docs/scripts/compare-verification-metadata.sh, so a pull request cannot relax the
#   check that checks it. Writes result (unchanged, accepted, refused) to GITHUB_OUTPUT and the comparison's lines to
#   the log and GITHUB_STEP_SUMMARY; exits 1 only for refused. Never writes the metadata file.
#
# Works on the git repository of the current directory. Environment: GITHUB_EVENT_NAME, GITHUB_REPOSITORY,
# GITHUB_OUTPUT, GITHUB_STEP_SUMMARY and RUNNER_TEMP from the runner; PR_AUTHOR, HEAD_REF and HEAD_REPO from the step's
# env: (the pull request's author login, head branch and head repository). Its test,
# build-system-change-test.sh, runs in tests.yml and by hand.
set -euo pipefail
export LC_ALL=C

output="${GITHUB_OUTPUT:-/dev/null}"
summary="${GITHUB_STEP_SUMMARY:-/dev/null}"

usage() {
  echo "usage: .github/workflows/build-apk/build-system-change.sh mode|compare"
  exit 2
}

# The paths of a build-system change (M1). Not anchored at the start and with an optional closing quote, so that a
# nested path and a path that git prints quoted match too.
build_system_paths='gradle/libs\.versions\.toml"?$|gradle/verification-metadata\.xml"?$|gradle/wrapper/|\.gradle\.kts"?$|buildSrc/|gradle\.properties"?$|docs/scripts/update-verification-metadata\.sh"?$|docs/scripts/compare-verification-metadata\.sh"?$|docs/scripts/aapt2-all-os\.init\.gradle\.kts"?$'

decide_mode() {
  local changed=false mode=normal paths matches dependabot_ref='^dependabot/[A-Za-z0-9._/-]+$'
  if [ "${GITHUB_EVENT_NAME:-}" != pull_request ]; then
    echo "Not a pull request: the normal build (verification-in-build-apk M11, M12)."
  else
    if paths="$(git diff --name-only --no-renames HEAD^1 HEAD --)"; then
      matches="$(grep -E "$build_system_paths" <<< "$paths" || true)"
      if [ -n "$matches" ]; then
        changed=true
        # The prefix keeps a crafted path from starting a workflow command.
        sed -n 's/^./build-system change: &/p' <<< "$matches"
      fi
    else
      echo "::warning::git diff failed; this pull request is treated as a build-system change."
      changed=true
    fi
    if [ "$changed" = true ]; then
      # A doubt leads to the strict mode, never to the write mode.
      if [ "${PR_AUTHOR:-}" = 'dependabot[bot]' ] && [[ "${HEAD_REF:-}" =~ $dependabot_ref ]] &&
        [ -n "${HEAD_REPO:-}" ] && [ "${HEAD_REPO:-}" = "${GITHUB_REPOSITORY:-}" ]; then
        mode=write
      else
        mode=strict
      fi
    fi
  fi
  printf 'build-system-changed=%s\nmode=%s\n' "$changed" "$mode" | tee -a "$output"
}

refuse() {
  echo "::error::$1"
  echo "result=refused" >> "$output"
  exit 1
}

compare_with_base() {
  local base tmp status=0 out n message
  if ! base="$(git rev-parse --verify --quiet 'HEAD^1^{commit}')"; then
    refuse "The base commit is not available."
  fi
  cd "$(git rev-parse --show-toplevel)"
  tmp="$(mktemp -d "${RUNNER_TEMP:-${TMPDIR:-/tmp}}/build-system-change.XXXXXX")"
  # shellcheck disable=SC2064 # tmp is fixed from here on
  trap "rm -rf '$tmp'" EXIT
  git show "$base:docs/scripts/compare-verification-metadata.sh" > "$tmp/compare-verification-metadata.sh" 2> /dev/null ||
    refuse "The base commit has no docs/scripts/compare-verification-metadata.sh."
  git show "$base:gradle/verification-metadata.xml" > "$tmp/verification-metadata.xml" 2> /dev/null ||
    refuse "The base commit has no gradle/verification-metadata.xml."
  echo "Comparing with docs/scripts/compare-verification-metadata.sh of the base commit $base."

  out="$(bash "$tmp/compare-verification-metadata.sh" "$tmp/verification-metadata.xml" gradle/verification-metadata.xml)" ||
    status=$?
  case "$status" in
    0)
      message="gradle/verification-metadata.xml is unchanged against the base."
      echo "$message"
      echo "$message" >> "$summary"
      echo "::notice::$message"
      echo "result=unchanged" >> "$output"
      ;;
    10)
      printf '%s\n' "$out"
      printf '%s\n\n```\n%s\n```\n' "gradle/verification-metadata.xml against the base:" "$out" >> "$summary"
      n="$(grep -c '^added ' <<< "$out" || true)"
      echo "::notice::gradle/verification-metadata.xml adds $n checksums to the base. See the job summary."
      echo "result=accepted" >> "$output"
      ;;
    *)
      echo "Refused (dependency-verification M5):"
      printf '%s\n' "$out"
      printf '%s\n\n```\n%s\n```\n' "Refused (dependency-verification M5):" "$out" >> "$summary"
      n="$(grep -c '^refused: ' <<< "$out" || true)"
      if [ "$n" -eq 0 ]; then n=1; fi
      echo "::error::gradle/verification-metadata.xml was refused against the base (reasons: $n). See the job summary."
      echo "result=refused" >> "$output"
      exit 1
      ;;
  esac
}

if [ "$#" -ne 1 ]; then usage; fi
case "$1" in
  mode) decide_mode ;;
  compare) compare_with_base ;;
  *) usage ;;
esac
