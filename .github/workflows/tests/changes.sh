#!/usr/bin/env bash
# Decides which test jobs of tests.yml run (ci-test-workflow M2, M3, T1-T4, design §4): maps changed paths to the
# tests of the table below and prints one line ‹test›=true|false per test.
#
#   changes.sh --files   reads the changed paths from standard input, one per line, and prints the lines to standard
#                        output; no API call, no environment variable.
#   changes.sh           CI mode, called by the job changes of tests.yml: lists the event's changed files with gh api
#                        (GH_TOKEN) and appends the lines to GITHUB_OUTPUT. Every test runs on a manual run, on a
#                        branch's first push, at an API limit and when the files cannot be listed.
#
# A later caller, such as a check of build-apk.yml whether a build is needed, uses --files or the CI mode in the same
# way.
set -euo pipefail
export LC_ALL=C

# ‹test› ‹pattern›: a test runs when a changed path matches one of its patterns. A pattern is a Bash case pattern
# matched against the whole path; * also matches /. The test * means every test.
readonly TABLE='
sign-action .github/actions/sign/*
sign-helper docs/scripts/sign-dev-apk.sh
sign-helper docs/scripts/sign-dev-apk-test.sh
sign-helper docs/scripts/sdk-tools.sh
* .github/workflows/tests.yml
* .github/workflows/tests/*
'
readonly ZERO=0000000000000000000000000000000000000000

# The tests in the order of their first row, each false until a path marks it.
tests=()
declare -A runs=()
while read -r test pattern; do
  if [ -z "$test" ] || [ "$test" = '*' ] || [ -n "${runs[$test]+set}" ]; then continue; fi
  tests+=("$test")
  runs[$test]=false
done <<< "$TABLE"

mark_all() {
  local test
  for test in "${tests[@]}"; do runs[$test]=true; done
}

# Marks the tests of the paths on standard input.
map() {
  local path test pattern
  while IFS= read -r path; do
    [ -n "$path" ] || continue
    while read -r test pattern; do
      [ -n "$test" ] || continue
      # shellcheck disable=SC2254 # the pattern is meant to be a pattern
      case "$path" in
        $pattern) if [ "$test" = '*' ]; then mark_all; else runs[$test]=true; fi ;;
      esac
    done <<< "$TABLE"
  done
}

outputs() {
  local test
  for test in "${tests[@]}"; do printf '%s=%s\n' "$test" "${runs[$test]}"; done
}

if [ $# -eq 1 ] && [ "$1" = --files ]; then
  map
  outputs
  exit 0
fi
if [ $# -ne 0 ]; then
  echo "Usage: changes.sh [--files]" >&2
  exit 2
fi

# ---- CI mode ----

tmp="$(mktemp -d "${TMPDIR:-/tmp}/changes.XXXXXX")"
trap 'rm -rf "$tmp"' EXIT
response="$tmp/response"
files="$tmp/files"

every() {
  echo "Every test runs: $1."
  mark_all
}
# gh api ARGS... into $response; on a failure every test runs.
fetch() {
  local status=0
  gh api "$@" > "$response" || status=$?
  if [ "$status" -ne 0 ]; then
    echo "::warning::Could not list the changed files: gh api exited with status $status; every test runs."
    mark_all
    return 1
  fi
}
unreadable() {
  echo "::warning::Could not read the list of changed files; every test runs."
  mark_all
}
event() { jq -r "$1" "$GITHUB_EVENT_PATH"; }

# Writes the changed paths to $files, or decides that every test runs and returns 1.
list() {
  case "$GITHUB_EVENT_NAME" in
    workflow_dispatch)
      every "a manual run"
      return 1
      ;;
    push)
      local before after count
      before="$(event '.before // ""')"
      after="$(event '.after // ""')"
      if [ "$before" = "$ZERO" ] || [ "$after" = "$ZERO" ]; then
        every "the first push of a branch"
        return 1
      fi
      fetch "repos/$GITHUB_REPOSITORY/compare/$before...$after" || return 1
      if ! count="$(jq '(.files // []) | length' "$response" 2> /dev/null)"; then
        unreadable
        return 1
      fi
      if [ "$count" -ge 300 ]; then
        every "the comparison lists 300 files or more, the API's limit"
        return 1
      fi
      jq -r '.files[]? | .filename, (.previous_filename // empty)' "$response" > "$files" 2> /dev/null \
        || { unreadable; return 1; }
      ;;
    pull_request)
      local number changed
      number="$(event '.pull_request.number')"
      changed="$(event '.pull_request.changed_files // 0')"
      if [ "$changed" -ge 3000 ]; then
        every "the pull request changes 3000 files or more, the API's limit"
        return 1
      fi
      fetch --paginate "repos/$GITHUB_REPOSITORY/pulls/$number/files?per_page=100" || return 1
      jq -r '.[] | .filename, (.previous_filename // empty)' "$response" > "$files" 2> /dev/null \
        || { unreadable; return 1; }
      ;;
    *)
      every "the event $GITHUB_EVENT_NAME"
      return 1
      ;;
  esac
}

if list; then
  echo "Changed files: $(grep -c . "$files" || true)"
  echo "::group::Changed files"
  cat "$files"
  echo "::endgroup::"
  map < "$files"
fi
for test in "${tests[@]}"; do
  if [ "${runs[$test]}" = true ]; then echo "$test: runs"; else echo "$test: skipped"; fi
done
outputs >> "$GITHUB_OUTPUT"
