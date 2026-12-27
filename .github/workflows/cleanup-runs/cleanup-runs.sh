#!/usr/bin/env bash
# Deletes finished workflow runs of $REPO that were created at least
# $MIN_AGE_DAYS days ago and whose outcome is selected.
#
# Outcomes:
#   succeeded  conclusion "success"
#   aborted    conclusion "cancelled"
#   failed     any other finished run (failure, timed_out, startup_failure, ...)
# Runs that have not finished (queued, in_progress, waiting, ...) are never deleted.
#
# DELETE_SUCCEEDED is one of (unset or empty is "No"):
#   No                                   no succeeded run is deleted
#   Yes, keep the reference builds       succeeded runs are deleted except the reference builds, the build-apk
#                                        runs that emulator-checks can use (listed before anything is deleted by
#                                        .github/scripts/reference_builds.py; cleanup-keeps-reference-build M1, M3)
#   Yes, including the reference builds  every succeeded run is deleted
#
# Environment: GH_TOKEN, REPO, DELETE_SUCCEEDED, DELETE_ABORTED, DELETE_FAILED,
# MIN_AGE_DAYS; REFERENCE_BUILDS (optional: the path of the command that lists the reference builds)
set -euo pipefail

: "${REPO:?REPO is not set}"
: "${MIN_AGE_DAYS:?MIN_AGE_DAYS is not set}"

if ! [[ "$MIN_AGE_DAYS" =~ ^[0-9]+$ ]]; then
  echo "::error::min_age_days must be a whole number >= 0, got '$MIN_AGE_DAYS'"
  exit 1
fi

keep=false
categories=()
case "${DELETE_SUCCEEDED:-}" in
  ""|"No") ;;
  "Yes, keep the reference builds") categories+=(succeeded); keep=true ;;
  "Yes, including the reference builds") categories+=(succeeded) ;;
  *)
    echo "::error::Delete succeeded runs must be \"No\", \"Yes, keep the reference builds\" or \"Yes, including the reference builds\", got '$DELETE_SUCCEEDED'"
    exit 1
    ;;
esac
REFERENCE_BUILDS="${REFERENCE_BUILDS:-$(dirname "$0")/../../scripts/reference_builds.py}"
[[ "${DELETE_ABORTED:-false}" == "true" ]] && categories+=(aborted)
[[ "${DELETE_FAILED:-false}" == "true" ]] && categories+=(failed)

if [[ ${#categories[@]} -eq 0 ]]; then
  echo "::notice::No outcome selected, nothing to delete."
  exit 0
fi

# The reference builds are listed before anything is deleted; without the list none could be told apart.
declare -A reference=()
if [[ "$keep" == true ]]; then
  if ! refs=$(REPOSITORY="$REPO" python3 "$REFERENCE_BUILDS"); then
    echo "::error::Nothing was deleted, because the reference builds could not be listed."
    exit 1
  fi
  while IFS= read -r line; do
    [[ -z "$line" ]] && continue
    if ! [[ "$line" =~ ^[0-9]+$ ]]; then
      echo "::error::Nothing was deleted: the list of reference builds holds a line that is not a run id: '$line'"
      exit 1
    fi
    reference[$line]=1
  done <<< "$refs"
  echo "Reference builds (kept): ${#reference[@]}"
fi

selected=$(IFS=,; echo "${categories[*]}")
cutoff=$(date -u -d "$MIN_AGE_DAYS days ago" +%Y-%m-%dT%H:%M:%SZ)
echo "Deleting runs with outcome [$selected] created before $cutoff"

# Collect all matching runs first; deleting while paginating would shift pages.
candidates=$(
  gh api --paginate "repos/$REPO/actions/runs?per_page=100" |
    jq -r --arg cutoff "$cutoff" --arg selected "$selected" '
      ($selected | split(",")) as $cats
      | .workflow_runs[]
      | select(.status == "completed" and .created_at < $cutoff)
      | (if .conclusion == "success" then "succeeded"
         elif .conclusion == "cancelled" then "aborted"
         else "failed" end) as $cat
      | select($cats | index($cat))
      | [.id, $cat, .created_at, .run_number, .html_url,
         (.name // "" | if . == "" then "-" else . end),
         (.head_branch // "" | if . == "" then "-" else . end)] | @tsv'
)

declare -A deleted=([succeeded]=0 [aborted]=0 [failed]=0)
errors=0
skipped=()

while IFS=$'\t' read -r id cat created number url name branch; do
  [[ -z "$id" ]] && continue
  if [[ "$cat" == succeeded && "$keep" == true && -n "${reference[$id]+x}" ]]; then
    echo "Kept run $id (succeeded, $created, $name #$number, branch $branch): a reference build"
    skipped+=("- $name run [#$number]($url), branch \`$branch\`, created \`$created\`")
    continue
  fi
  if gh api -X DELETE "repos/$REPO/actions/runs/$id" --silent; then
    echo "Deleted run $id ($cat, $created, $name)"
    deleted[$cat]=$((deleted[$cat] + 1))
  else
    echo "::warning::Could not delete run $id ($cat, $created, $name)"
    errors=$((errors + 1))
  fi
done <<< "$candidates"

summary() {
  if [[ -n "${GITHUB_STEP_SUMMARY:-}" ]]; then cat >> "$GITHUB_STEP_SUMMARY"; else cat; fi
}

{
  echo "## Deleted workflow runs"
  echo
  echo "Created before: \`$cutoff\` (at least $MIN_AGE_DAYS days old)"
  echo
  echo "| Outcome | Deleted |"
  echo "|---|---|"
  for cat in "${categories[@]}"; do
    echo "| $cat | ${deleted[$cat]} |"
  done
  if [[ "$keep" == true ]]; then
    echo
    echo "### Skipped: reference builds"
    echo
    if [[ ${#skipped[@]} -eq 0 ]]; then
      echo "None: no succeeded run that is old enough to delete is a reference build."
    else
      echo "These succeeded runs are old enough to delete but were kept, because emulator-checks can use them:"
      echo
      printf '%s\n' "${skipped[@]}"
    fi
  fi
  if [[ $errors -gt 0 ]]; then
    echo
    echo "**$errors run(s) could not be deleted.** See the job log."
  fi
} | summary

[[ $errors -eq 0 ]]
