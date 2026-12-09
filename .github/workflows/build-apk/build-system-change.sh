#!/usr/bin/env bash
# The build-system change steps of the job build in build-apk.yml (verification-in-build-apk M1, M15, T1, T3;
# test-app-verification M1, T2).
#
# Usage: .github/workflows/build-apk/build-system-change.sh mode|compare
#
# mode: decides how build builds. On a pull request it lists the files that differ between the checked-out merge
#   commit and its first parent and writes build-system-changed (true|false) and mode (normal, strict, write) to
#   GITHUB_OUTPUT: normal without a build-system change, write for a Dependabot pull request with one, strict for every
#   other pull request with one. Every other event is normal, without a git call.
# compare: compares each of the three metadata files of the working tree (NEW), gradle/verification-metadata.xml and
#   the test apps' tools/test-apps/‹app›/gradle/verification-metadata.xml, with the same file of the base commit HEAD^1
#   (OLD), with the base commit's docs/scripts/compare-verification-metadata.sh, so a pull request cannot relax the
#   check that checks it (test-app-verification M1, T2). A test app's file the base lacks is compared against the
#   allowed head with an empty <components>; a file the working tree lacks is refused. Writes result to GITHUB_OUTPUT:
#   refused when one file is refused, else accepted when one file adds entries, else unchanged; writes the lines of
#   each file to the log and GITHUB_STEP_SUMMARY; exits 1 only for refused. Never writes a metadata file.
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

# The three metadata files (test-app-verification M1, T2): the app's build's and each test app's.
metadata_files='gradle/verification-metadata.xml
tools/test-apps/probe/gradle/verification-metadata.xml
tools/test-apps/slot-occupier/gradle/verification-metadata.xml'

# compare_file PATH: compares PATH of the working tree with PATH of the base commit and sets any_refused or
# any_accepted. A test app's file the base lacks is compared against the base's allowed head (the head of the base's
# gradle/verification-metadata.xml, which the same comparison checks) with an empty <components>, so it may only add
# entries; a file the working tree lacks is refused.
compare_file() {
  local path="$1" old="$tmp/old.xml" status=0 out n message
  if git cat-file -e "$base:$path" 2> /dev/null; then
    git show "$base:$path" > "$old"
  elif [ "$path" != gradle/verification-metadata.xml ]; then
    { sed -n '1,/^   <components>$/p' "$tmp/root.xml"; printf '   </components>\n</verification-metadata>\n'; } > "$old"
    message="$path is new: it is compared against the allowed head with an empty <components>."
    echo "$message"
    echo "$message" >> "$summary"
  fi
  if [ ! -f "$path" ] || [ -L "$path" ]; then
    out="refused: $path is missing in the pull request"
    status=1
  else
    out="$(bash "$tmp/compare-verification-metadata.sh" "$old" "$path")" || status=$?
  fi
  case "$status" in
    0)
      message="$path is unchanged against the base."
      echo "$message"
      echo "$message" >> "$summary"
      echo "::notice::$message"
      ;;
    10)
      echo "$path against the base:"
      printf '%s\n' "$out"
      printf '%s\n\n```\n%s\n```\n' "$path against the base:" "$out" >> "$summary"
      n="$(grep -c '^added ' <<< "$out" || true)"
      echo "::notice::$path adds $n checksums to the base. See the job summary."
      any_accepted=1
      ;;
    *)
      echo "$path: refused (dependency-verification M5):"
      printf '%s\n' "$out"
      printf '%s\n\n```\n%s\n```\n' "$path: refused (dependency-verification M5):" "$out" >> "$summary"
      n="$(grep -c '^refused: ' <<< "$out" || true)"
      if [ "$n" -eq 0 ]; then n=1; fi
      echo "::error::$path was refused against the base (reasons: $n). See the job summary."
      any_refused=1
      ;;
  esac
}

compare_with_base() {
  local base tmp path any_refused=0 any_accepted=0
  if ! base="$(git rev-parse --verify --quiet 'HEAD^1^{commit}')"; then
    refuse "The base commit is not available."
  fi
  cd "$(git rev-parse --show-toplevel)"
  tmp="$(mktemp -d "${RUNNER_TEMP:-${TMPDIR:-/tmp}}/build-system-change.XXXXXX")"
  # shellcheck disable=SC2064 # tmp is fixed from here on
  trap "rm -rf '$tmp'" EXIT
  git show "$base:docs/scripts/compare-verification-metadata.sh" > "$tmp/compare-verification-metadata.sh" 2> /dev/null ||
    refuse "The base commit has no docs/scripts/compare-verification-metadata.sh."
  git show "$base:gradle/verification-metadata.xml" > "$tmp/root.xml" 2> /dev/null ||
    refuse "The base commit has no gradle/verification-metadata.xml."
  echo "Comparing with docs/scripts/compare-verification-metadata.sh of the base commit $base."

  for path in $metadata_files; do
    compare_file "$path"
  done
  if [ "$any_refused" -eq 1 ]; then
    echo "result=refused" >> "$output"
    exit 1
  elif [ "$any_accepted" -eq 1 ]; then
    echo "result=accepted" >> "$output"
  else
    echo "result=unchanged" >> "$output"
  fi
}

if [ "$#" -ne 1 ]; then usage; fi
case "$1" in
  mode) decide_mode ;;
  compare) compare_with_base ;;
  *) usage ;;
esac
