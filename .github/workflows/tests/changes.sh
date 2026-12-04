#!/usr/bin/env bash
# Decides which test jobs of tests.yml run (ci-test-workflow M2, M3, T1-T4) and writes sign-action=true|false and
# sign-helper=true|false to GITHUB_OUTPUT. The changed paths come from git diff on the job's full clone; every test
# runs on a manual run, on a push without a before commit and when git diff fails.
set -euo pipefail
case "$GITHUB_EVENT_NAME" in
  pull_request) range=(HEAD^1 HEAD --) ;; # the checked-out merge commit against the base it merges into
  push) [[ "$BEFORE" =~ ^0*$ ]] || range=("$BEFORE" "$AFTER" --) ;;
esac
all=true paths=''
if [ -z "${range+set}" ]; then echo "Every test runs."
elif paths="$(git diff --name-only --no-renames "${range[@]}")"; then all=false; sed -n 's/^./changed: &/p' <<< "$paths"
else echo "::warning::git diff failed; every test runs."; fi
# One regex per test, not anchored at the start, so that a path git quotes matches too; the workflow's files run both.
workflow='\.github/workflows/tests(\.yml$|/)'
run() { if [ "$all" = true ] || grep -qE "$1|$workflow" <<< "$paths"; then echo true; else echo false; fi; }
{ echo "sign-action=$(run '\.github/actions/sign/')"
  echo "sign-helper=$(run 'docs/scripts/(sign-dev-apk|sign-dev-apk-test|sdk-tools)\.sh$')"; } | tee -a "$GITHUB_OUTPUT"
