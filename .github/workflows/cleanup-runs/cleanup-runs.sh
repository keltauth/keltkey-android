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
# Environment: GH_TOKEN, REPO, DELETE_SUCCEEDED, DELETE_ABORTED, DELETE_FAILED,
# MIN_AGE_DAYS
set -euo pipefail

: "${REPO:?REPO is not set}"
: "${MIN_AGE_DAYS:?MIN_AGE_DAYS is not set}"

if ! [[ "$MIN_AGE_DAYS" =~ ^[0-9]+$ ]]; then
  echo "::error::min_age_days must be a whole number >= 0, got '$MIN_AGE_DAYS'"
  exit 1
fi

categories=()
[[ "${DELETE_SUCCEEDED:-false}" == "true" ]] && categories+=(succeeded)
[[ "${DELETE_ABORTED:-false}" == "true" ]] && categories+=(aborted)
[[ "${DELETE_FAILED:-false}" == "true" ]] && categories+=(failed)

if [[ ${#categories[@]} -eq 0 ]]; then
  echo "::notice::No outcome selected, nothing to delete."
  exit 0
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
      | [.id, $cat, .created_at, .name] | @tsv'
)

declare -A deleted=([succeeded]=0 [aborted]=0 [failed]=0)
errors=0

while IFS=$'\t' read -r id cat created name; do
  [[ -z "$id" ]] && continue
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
  if [[ $errors -gt 0 ]]; then
    echo
    echo "**$errors run(s) could not be deleted.** See the job log."
  fi
} | summary

[[ $errors -eq 0 ]]
