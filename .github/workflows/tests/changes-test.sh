#!/usr/bin/env bash
# Tests changes.sh (ci-test-workflow M7, design §6.1): lists of changed files in, outputs out, and the CI mode with a
# stub gh. Run by the job changes of tests.yml before changes.sh, and by hand:
# .github/workflows/tests/changes-test.sh
set -euo pipefail
export LC_ALL=C

here="$(cd "$(dirname "$0")" && pwd)"
changes="$here/changes.sh"
top="$(mktemp -d "${TMPDIR:-/tmp}/changes-test.XXXXXX")"
trap 'rm -rf "$top"' EXIT
failures=0

# A stub gh first on PATH: logs its arguments, prints $GH_RESPONSE, or exits 1 when GH_FAIL is 1.
mkdir "$top/bin"
cat > "$top/bin/gh" <<'EOF'
#!/usr/bin/env bash
printf '%s\n' "$*" >> "$STUB_DIR/gh.log"
if [ "${GH_FAIL:-0}" = 1 ]; then
  echo "HTTP 403: Resource not accessible by integration" >&2
  exit 1
fi
cat "$GH_RESPONSE"
EOF
chmod +x "$top/bin/gh"
export PATH="$top/bin:$PATH" STUB_DIR="$top"

both() { printf 'sign-action=%s\nsign-helper=%s\n' "$1" "$2"; }

# files NAME EXPECTED_ACTION EXPECTED_HELPER PATH...: --files with the paths, one per line.
files() {
  local name="$1" action="$2" helper="$3" actual
  shift 3
  actual="$(if [ $# -gt 0 ]; then printf '%s\n' "$@"; fi | "$changes" --files)"
  if [ "$actual" = "$(both "$action" "$helper")" ]; then
    echo "ok --files: $name"
  else
    failures=$((failures + 1))
    printf 'FAIL --files: %s\nexpected:\n%s\nactual:\n%s\n' "$name" "$(both "$action" "$helper")" "$actual"
  fi
}

files "the action's module" true false .github/actions/sign/sign.mjs
files "a file deeper in the action's folder" true false .github/actions/sign/a/b.txt
files "the helper" false true docs/scripts/sign-dev-apk.sh
files "the helper's test" false true docs/scripts/sign-dev-apk-test.sh
files "sdk-tools.sh" false true docs/scripts/sdk-tools.sh
files "tests.yml" true true .github/workflows/tests.yml
files "changes.sh" true true .github/workflows/tests/changes.sh
files "paths next to the patterns" false false .github/actions/signer/x .github/actions/sign \
  docs/scripts/sign-dev-apk.sh.orig docs/scripts/sdk-tools.sh/x README.md
files "no input" false false
files "only empty lines" false false '' ''
files "paths of different tests" true true README.md .github/actions/sign/action.yml docs/scripts/sdk-tools.sh

# ci NAME EVENT EVENT_JSON RESPONSE_JSON: runs the CI mode; sets status, log, output and gh_log.
ci() {
  case_name="$1"
  printf '%s' "$3" > "$top/event.json"
  printf '%s' "$4" > "$top/response.json"
  : > "$top/output"
  : > "$top/gh.log"
  status=0
  GITHUB_EVENT_NAME="$2" GITHUB_EVENT_PATH="$top/event.json" GITHUB_REPOSITORY=o/r GITHUB_OUTPUT="$top/output" \
    GH_RESPONSE="$top/response.json" GH_TOKEN=token "$changes" > "$top/log" 2>&1 || status=$?
  case_failed=0
  : > "$top/why"
}
check() { # DESCRIPTION COMMAND...
  local what="$1"
  shift
  if ! "$@"; then
    case_failed=1
    echo "expected: $what" >> "$top/why"
  fi
}
end() {
  if [ "$case_failed" -eq 0 ]; then
    echo "ok CI mode: $case_name"
    return 0
  fi
  failures=$((failures + 1))
  echo "FAIL CI mode: $case_name"
  cat "$top/why"
  echo "log:"
  cat "$top/log"
  echo "output:"
  cat "$top/output"
}
eq() { [ "$1" = "$2" ]; }
has() { grep -qxF -- "$2" "$1"; }
outputs() { check "exit status 0" eq "$status" 0; check "the outputs $1 $2" eq "$(cat "$top/output")" "$(both "$1" "$2")"; }
no_gh() { check "gh not called" eq "$(cat "$top/gh.log")" ""; }

pages='[{"filename":"README.md"},{"filename":"app/x.kt"}]
[{"filename":".github/actions/sign/action.yml"}]'
before=1111111111111111111111111111111111111111
after=2222222222222222222222222222222222222222

ci "a manual run" workflow_dispatch '{}' ''
outputs true true
no_gh
check "the reason" has "$top/log" "Every test runs: a manual run."
end

ci "a branch's first push" push "{\"before\":\"0000000000000000000000000000000000000000\",\"after\":\"$after\"}" ''
outputs true true
no_gh
check "the reason" has "$top/log" "Every test runs: the first push of a branch."
end

ci "a push that changes the helper" push "{\"before\":\"$before\",\"after\":\"$after\"}" \
  '{"files":[{"filename":"docs/scripts/sign-dev-apk.sh"},{"filename":"README.md"}]}'
outputs false true
check "gh called with the comparison" eq "$(cat "$top/gh.log")" "api repos/o/r/compare/$before...$after"
check "the count" has "$top/log" "Changed files: 2"
check "the group" has "$top/log" "::group::Changed files"
check "sign-action skipped" has "$top/log" "sign-action: skipped"
check "sign-helper runs" has "$top/log" "sign-helper: runs"
end

ci "a push whose comparison lists 300 files" push "{\"before\":\"$before\",\"after\":\"$after\"}" \
  "$(jq -cn '{files: [range(300) | {filename: "README.md"}]}')"
outputs true true
check "the reason" has "$top/log" "Every test runs: the comparison lists 300 files or more, the API's limit."
end

ci "a pull request with two pages" pull_request '{"pull_request":{"number":7,"changed_files":3}}' "$pages"
outputs true false
check "gh called with the files of the pull request" eq "$(cat "$top/gh.log")" \
  "api --paginate repos/o/r/pulls/7/files?per_page=100"
check "the count" has "$top/log" "Changed files: 3"
check "the path of the second page" has "$top/log" ".github/actions/sign/action.yml"
end

ci "a pull request that changes only README.md" pull_request '{"pull_request":{"number":7,"changed_files":1}}' \
  '[{"filename":"README.md"}]'
outputs false false
check "sign-action skipped" has "$top/log" "sign-action: skipped"
check "sign-helper skipped" has "$top/log" "sign-helper: skipped"
end

ci "a pull request that moves a file out of the action's folder" pull_request \
  '{"pull_request":{"number":7,"changed_files":1}}' \
  '[{"filename":"docs/x.mjs","previous_filename":".github/actions/sign/x.mjs","status":"renamed"}]'
outputs true false
end

ci "a pull request that changes 3000 files" pull_request '{"pull_request":{"number":7,"changed_files":3000}}' ''
outputs true true
no_gh
check "the reason" has "$top/log" "Every test runs: the pull request changes 3000 files or more, the API's limit."
end

GH_FAIL=1 ci "gh failing" pull_request '{"pull_request":{"number":7,"changed_files":1}}' ''
outputs true true
check "the warning" has "$top/log" \
  "::warning::Could not list the changed files: gh api exited with status 1; every test runs."
end

ci "gh printing something other than JSON" pull_request '{"pull_request":{"number":7,"changed_files":1}}' '<html>'
outputs true true
check "the warning" has "$top/log" "::warning::Could not read the list of changed files; every test runs."
end

ci "an unknown event" schedule '{}' ''
outputs true true
no_gh
check "the reason" has "$top/log" "Every test runs: the event schedule."
end

status=0
"$changes" --other > "$top/log" 2>&1 || status=$?
if [ "$status" -eq 2 ] && [ "$(cat "$top/log")" = "Usage: changes.sh [--files]" ]; then
  echo "ok usage"
else
  failures=$((failures + 1))
  echo "FAIL usage: status $status, output:"
  cat "$top/log"
fi

if [ "$failures" -gt 0 ]; then
  echo "$failures case(s) failed."
  exit 1
fi
echo "All tests of changes.sh passed."
