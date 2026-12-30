#!/usr/bin/env bash
# Decides which test jobs of tests.yml run (ci-test-workflow M2, M3, T1-T4; workflow-script-folders M3;
# verification-in-build-apk M8, T10; emulator-checks M21;
# emulator-checks-split T5; cleanup-keeps-reference-build T5; codeql-kotlin-hold T4; cloud-hsm-signing T13; cloud-hsm-cleanup T3;
# check-play-signing T8; build-warnings T6) and writes
# sign-action, sign-helper, signing-proof, pinned-lists, metadata-comparison, metadata-push, verification-canary,
# build-system-change, reviewed-versions, emulator-checks, reference-builds, cleanup-runs,
# codeql-kotlin-hold, play-hsm-version, play-hsm-bundle-check, sign-bundle-hsm, play-signing-infra, check-play-signing and
# dependency-updates, each
# true|false, to GITHUB_OUTPUT.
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

# codeql-kotlin-hold: the check reads dependabot.yml and codeql.yml.
codeql_kotlin_hold=$all
if grep -qE '\.github/workflows/codeql-kotlin-hold/|\.github/dependabot\.yml$|\.github/workflows/codeql\.yml$' <<< "$paths"; then
  codeql_kotlin_hold=true
fi

# metadata-comparison
metadata_comparison=$all
if grep -qE 'docs/scripts/(compare-verification-metadata|verification-metadata-test)\.sh$' <<< "$paths"; then
  metadata_comparison=true
fi

# metadata-push: its test runs the real comparison.
metadata_push=$all
if grep -qE '\.github/workflows/build-apk/push-verification-metadata(-test)?\.sh$|docs/scripts/compare-verification-metadata\.sh$' \
  <<< "$paths"; then
  metadata_push=true
fi

# verification-canary
verification_canary=$all
if grep -qE '\.github/workflows/build-apk/verification-canary(-test)?\.sh$' <<< "$paths"; then
  verification_canary=true
fi

# build-system-change: its test runs the real comparison.
build_system_change=$all
if grep -qE '\.github/workflows/build-apk/build-system-change(-test)?\.sh$|docs/scripts/compare-verification-metadata\.sh$' \
  <<< "$paths"; then
  build_system_change=true
fi

# reviewed-versions: okhttp and CameraX are pinned in the version catalog.
reviewed_versions=$all
if grep -qE 'gradle/libs\.versions\.toml$' <<< "$paths"; then
  reviewed_versions=true
fi

# play-hsm-version
play_hsm_version=$all
if grep -qE '\.github/workflows/prepare-play-hsm/version(-test)?\.py$' <<< "$paths"; then
  play_hsm_version=true
fi

# play-hsm-bundle-check
play_hsm_bundle_check=$all
if grep -qE '\.github/workflows/prepare-play-hsm/check-bundle(-test)?\.sh$' <<< "$paths"; then
  play_hsm_bundle_check=true
fi

# sign-bundle-hsm
sign_bundle_hsm=$all
if grep -qE '\.github/actions/sign-bundle-hsm/' <<< "$paths"; then
  sign_bundle_hsm=true
fi

# play-signing-infra
play_signing_infra=$all
if grep -qE 'infra/play-signing/' <<< "$paths"; then
  play_signing_infra=true
fi

# check-play-signing: the check's script and test, the workflow file, and the main.tf whose conditions the test
# compares them with.
check_play_signing=$all
if grep -qE '\.github/workflows/check-play-signing/|\.github/workflows/check-play-signing\.yml$|infra/play-signing/main\.tf$' <<< "$paths"; then
  check_play_signing=true
fi

# emulator-checks: the scripts that need no device (emulator-checks M21), the groups' steps, which plan-test.py
# checks against the parts table (emulator-checks-split T5), and ui.py, whose dump parsing plan-test.py tests.
emulator_checks=$all
if grep -qE '\.github/workflows/emulator-checks/((plan|report)(-test)?|g[1-9]|ui)\.py$|\.github/scripts/reference_builds\.py$' <<< "$paths"; then
  emulator_checks=true
fi

# reference-builds: its test also checks that plan.py imports the shared definition.
reference_builds=$all
if grep -qE '\.github/scripts/(reference_builds|reference-builds-test)\.py$|\.github/workflows/emulator-checks/plan\.py$' <<< "$paths"; then
  reference_builds=true
fi

# cleanup-runs: its test also reads the workflow's options.
cleanup_runs=$all
if grep -qE '\.github/workflows/cleanup-runs(\.yml$|/)' <<< "$paths"; then
  cleanup_runs=true
fi

# dependency-updates: the summary script of build-apk's job build and its test.
dependency_updates=$all
if grep -qE '\.github/workflows/build-apk/dependency-updates(-test)?\.py$' <<< "$paths"; then
  dependency_updates=true
fi

printf 'sign-action=%s\nsign-helper=%s\nsigning-proof=%s\npinned-lists=%s\nmetadata-comparison=%s\nmetadata-push=%s\nverification-canary=%s\nbuild-system-change=%s\nreviewed-versions=%s\nemulator-checks=%s\nreference-builds=%s\ncleanup-runs=%s\ncodeql-kotlin-hold=%s\nplay-hsm-version=%s\nplay-hsm-bundle-check=%s\nsign-bundle-hsm=%s\nplay-signing-infra=%s\ncheck-play-signing=%s\ndependency-updates=%s\n' \
  "$sign_action" "$sign_helper" "$signing_proof" "$pinned_lists" \
  "$metadata_comparison" "$metadata_push" "$verification_canary" "$build_system_change" "$reviewed_versions" \
  "$emulator_checks" "$reference_builds" "$cleanup_runs" "$codeql_kotlin_hold" \
  "$play_hsm_version" "$play_hsm_bundle_check" "$sign_bundle_hsm" "$play_signing_infra" \
  "$check_play_signing" "$dependency_updates" | tee -a "$GITHUB_OUTPUT"
