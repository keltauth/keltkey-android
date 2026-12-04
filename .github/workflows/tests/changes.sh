#!/usr/bin/env bash
# Decides which test jobs of tests.yml run (ci-test-workflow M2, M3, T1-T4; workflow-script-folders M3) and writes
# sign-action, sign-helper, signing-proof and pinned-lists, each true|false, to GITHUB_OUTPUT.
#
# Environment: GITHUB_EVENT_NAME and GITHUB_OUTPUT are set by the runner. BEFORE and AFTER are set by the step
# "List the changed files" in tests.yml from github.event.before and github.event.after (the push event's payload);
# the script reads them only on a push.
set -euo pipefail

# The commits to compare. Without a range every test runs: a manual run, or a branch's first push.
case "$GITHUB_EVENT_NAME" in
  pull_request)
    # The checked-out merge commit against the base it merges into.
    range=(HEAD^1 HEAD --)
    ;;
  push)
    # A branch's first push has no before commit (all zeros).
    if [[ ! "$BEFORE" =~ ^0*$ ]]; then
      range=("$BEFORE" "$AFTER" --)
    fi
    ;;
esac

# The changed paths; when they cannot be listed, every test runs.
all=true
paths=''
if [ -z "${range+set}" ]; then
  echo "Every test runs."
elif paths="$(git diff --name-only --no-renames "${range[@]}")"; then
  all=false
  sed -n 's/^./changed: &/p' <<< "$paths"
else
  echo "::warning::git diff failed; every test runs."
fi

# A change to the test workflow's own files runs every test.
if grep -qE '\.github/workflows/tests(\.yml$|/)' <<< "$paths"; then
  all=true
fi

# The regexes are not anchored at the start, so that a path git quotes matches too.

# sign-action
sign_action=$all
if grep -qE '\.github/actions/sign/' <<< "$paths"; then
  sign_action=true
fi

# sign-helper
sign_helper=$all
if grep -qE 'docs/scripts/(sign-dev-apk|sign-dev-apk-test|sdk-tools)\.sh$' <<< "$paths"; then
  sign_helper=true
fi

# signing-proof
signing_proof=$all
if grep -qE '\.github/workflows/signing-certificates/' <<< "$paths"; then
  signing_proof=true
fi

# pinned-lists
pinned_lists=$all
if grep -qE '\.github/workflows/update-pinned-lists/' <<< "$paths"; then
  pinned_lists=true
fi

printf 'sign-action=%s\nsign-helper=%s\nsigning-proof=%s\npinned-lists=%s\n' \
  "$sign_action" "$sign_helper" "$signing_proof" "$pinned_lists" | tee -a "$GITHUB_OUTPUT"
