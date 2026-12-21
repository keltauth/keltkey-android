#!/usr/bin/env bash
# The job update pinned lists (pinned-list-updates M2-M7, T1, T4, T8-T11, design §4 and §6): downloads the
# privileged-browser list and the Public Suffix List, compares each byte for byte with its copy on main, and on a
# difference pushes one commit on main's tip to list-update/pinned-lists and opens or updates the update issue. It
# writes no other ref, never force-pushes, creates no pull request and never writes a download to the log.
#
# Inputs: GH_TOKEN, GITHUB_REPOSITORY, GITHUB_RUN_ID, GITHUB_SERVER_URL, GITHUB_STEP_SUMMARY, RUNNER_TEMP. For the test
# only: REPO_DIR (default: the clone this script lies in, three folders above it).
set -euo pipefail
export LC_ALL=C

here="$(cd "$(dirname "$0")" && pwd)"
compare="$here/compare-pinned-lists.py"
REPO_DIR="${REPO_DIR:-$(cd "$here/../../.." && pwd)}"
branch=list-update/pinned-lists
target="refs/heads/$branch"
base=main
marker='<!-- list-update/pinned-lists -->'
bot_name='github-actions[bot]'
bot_email='41898282+github-actions[bot]@users.noreply.github.com'
export GIT_AUTHOR_NAME="$bot_name" GIT_AUTHOR_EMAIL="$bot_email" GIT_COMMITTER_NAME="$bot_name" \
  GIT_COMMITTER_EMAIL="$bot_email"

keys="browser psl"
# The constants of each list, read with get KEY FIELD.
# shellcheck disable=SC2034
{
  browser_path=app/src/main/res/raw/privileged_apps.json
  browser_url=https://www.gstatic.com/gpm-passkeys-privileged-apps/apps.json
  browser_limit=1048576
  browser_label="privileged-browser list"
  psl_path=app/src/main/res/raw/public_suffix_list.dat
  psl_url=https://publicsuffix.org/list/public_suffix_list.dat
  psl_limit=4194304
  psl_label="Public Suffix List"
}

g() { git -C "$REPO_DIR" "$@"; }
fail() { echo "::error::$1"; exit 1; }
get() { local name="$1_$2"; printf '%s' "${!name}"; } # get KEY FIELD
set_state() { printf -v "$1_state" '%s' "$2"; printf -v "$1_reason" '%s' "${3:-}"; } # set_state KEY STATE [REASON]
one_line() { tr '\r\n' '  ' | sed 's/  *$//'; }
remote_tip() { # sets tip to the tip of $target on origin, or to nothing
  local listing sha ref
  tip=""
  listing="$(g ls-remote origin "$target")" || fail "git ls-remote failed for $branch."
  while read -r sha ref; do
    if [ "$ref" = "$target" ]; then tip="$sha"; fi
  done <<< "$listing"
}

# 1. The inputs.
[[ "${GITHUB_REPOSITORY:-}" =~ ^[A-Za-z0-9_.-]+/[A-Za-z0-9_.-]+$ ]] || fail "GITHUB_REPOSITORY is not owner/name."
[[ "${GITHUB_RUN_ID:-}" =~ ^[0-9]+$ ]] || fail "GITHUB_RUN_ID is not a number."
[[ "${GITHUB_SERVER_URL:-}" =~ ^https://[A-Za-z0-9.-]+$ ]] || fail "GITHUB_SERVER_URL is not an https URL of a host."
[ -n "${GITHUB_STEP_SUMMARY:-}" ] || fail "GITHUB_STEP_SUMMARY is not set."
[ -d "${RUNNER_TEMP:-}" ] || fail "RUNNER_TEMP is not a folder."
run_url="$GITHUB_SERVER_URL/$GITHUB_REPOSITORY/actions/runs/$GITHUB_RUN_ID"
compare_url="$GITHUB_SERVER_URL/$GITHUB_REPOSITORY/compare/$base...$branch?expand=1"
work="$(mktemp -d "$RUNNER_TEMP/pinned-lists.XXXXXX")"
trap 'rm -rf "$work"' EXIT

failed=0
changed=0
holds=0       # 1 when the branch holds this run's update
recreated=0
issue_url=""

# The job summary (design §7.3); OUTCOME is the closing sentence.
write_summary() { # OUTCOME
  local key state
  {
    echo "### Pinned lists"
    echo
    for key in $keys; do
      state="$(get "$key" state)"
      if [ "$state" = failed ]; then
        echo "- $(get "$key" label): failed: $(get "$key" reason)"
      else
        echo "- $(get "$key" label): $state"
      fi
    done
    echo
    if [ -s "$work/out/report.md" ]; then
      cat "$work/out/report.md"
      echo
    fi
    if [ "$holds" -eq 1 ]; then
      echo "Branch: \`$branch\` · [open the pull request]($compare_url)"
      echo
    fi
    if [ -n "$issue_url" ]; then
      echo "Issue: $issue_url"
      echo
    fi
    echo "$1"
  } >> "$GITHUB_STEP_SUMMARY"
}
finish() { # OUTCOME: summary, then exit 1 if a list failed
  write_summary "$1"
  [ "$failed" -eq 0 ] || exit 1
  exit 0
}

# 2. The base: main's tip.
g fetch --quiet origin "refs/heads/$base" || fail "git fetch of $base failed."
base_sha="$(g rev-parse --verify 'FETCH_HEAD^{commit}')" || fail "The fetched $base is not a commit."

# 3. Each list on its own (T8).
for key in $keys; do
  path="$(get "$key" path)"
  label="$(get "$key" label)"
  pinned="$work/pinned-$key"
  new="$work/new-$key"
  reason=""
  if ! g show "$base_sha:$path" > "$pinned" 2> /dev/null; then
    reason="The pinned copy of the $label, $path, is missing on $base."
  else
    rc=0
    curl --fail --silent --show-error --location --proto =https --proto-redir =https --tlsv1.2 --max-time 120 \
      --retry 3 --retry-delay 10 --max-filesize "$(get "$key" limit)" --output "$new" "$(get "$key" url)" \
      2> "$work/curl-$key.err" || rc=$?
    if [ "$rc" -ne 0 ]; then
      message="$(awk 'NF { line = $0 } END { print line }' "$work/curl-$key.err" | one_line)"
      reason="The $label could not be downloaded: ${message:-curl exited with $rc}. Nothing is pushed for it."
    elif ! check="$(python3 "$compare" check "$key" "$pinned" 2>&1)"; then
      reason="The pinned copy of the $label on $base is malformed: $(printf '%s' "$check" | one_line)."
    elif ! check="$(python3 "$compare" check "$key" "$new" 2>&1)"; then
      reason="The downloaded $label is malformed: $(printf '%s' "$check" | one_line). Nothing is pushed for it."
    fi
  fi
  if [ -n "$reason" ]; then
    set_state "$key" failed "$reason"
    failed=1
    echo "::error::$reason"
  elif cmp -s "$pinned" "$new"; then
    set_state "$key" unchanged
  else
    set_state "$key" changed
    changed=1
  fi
done

# 4. No change (T10; with a failed list, a waiting branch stays as it is, T8).
if [ "$changed" -eq 0 ]; then
  if [ "$failed" -eq 1 ]; then
    finish "Nothing was pushed."
  fi
  remote_tip
  if [ -n "$tip" ]; then
    warning="$branch exists although $base holds the current lists; delete the branch and close its issue."
    echo "::warning::$warning"
    finish "$warning"
  fi
  echo "::notice::Both lists are current; nothing was pushed."
  finish "Both lists are current; nothing was pushed."
fi

# 5. Classify (design §5.3).
set -- compare "$work/out" --run-url "$run_url"
for key in $keys; do
  if [ "$(get "$key" state)" != failed ]; then
    set -- "$@" "--$key" "$work/pinned-$key" "$work/new-$key"
  fi
done
if ! out="$(python3 "$compare" "$@" 2>&1)"; then
  fail "The comparison failed: $(printf '%s' "$out" | one_line)"
fi
subject="$(sed -n 1p "$work/out/message")"
[ -n "$subject" ] || fail "The comparison wrote no commit message."

# 6. The tree and the commit: main's tree with the changed list file(s) replaced (T1).
index="$work/index"
GIT_INDEX_FILE="$index" g read-tree "$base_sha"
for key in $keys; do
  if [ "$(get "$key" state)" = changed ]; then
    blob="$(g hash-object -w "$work/new-$key")"
    GIT_INDEX_FILE="$index" g update-index --cacheinfo "100644,$blob,$(get "$key" path)"
  fi
done
tree="$(GIT_INDEX_FILE="$index" g write-tree)"
commit="$(g commit-tree "$tree" -p "$base_sha" -F "$work/out/message")"

# 7. The branch (design §6).
remote_tip
if [ -n "$tip" ]; then
  if [ "$failed" -eq 1 ]; then
    echo "::notice::$branch is left unchanged because a list failed."
    finish "$branch is left unchanged because a list failed."
  fi
  g fetch --quiet origin "$tip" || fail "git fetch of $branch failed."
  same=1
  for key in $keys; do
    path="$(get "$key" path)"
    wanted="$(g rev-parse --verify "$tree:$path")"
    tip_blob="$(g rev-parse --verify --quiet "$tip:$path" || true)"
    [ "$tip_blob" = "$wanted" ] || same=0
  done
  if [ "$same" -eq 1 ]; then
    holds=1
    echo "::notice::$branch already holds this update."
    finish "$branch already holds this update."
  fi
  if ! out="$(g push --quiet origin --delete "$target" 2>&1)"; then
    fail "$branch could not be deleted for its recreation: $(printf '%s' "$out" | one_line)"
  fi
  if ! out="$(g push --quiet origin "$commit:$target" 2>&1)"; then
    fail "$branch was deleted but not pushed anew: $(printf '%s' "$out" | one_line). Re-run the workflow; it pushes the branch as new."
  fi
  recreated=1
else
  if ! out="$(g push --quiet origin "$commit:$target" 2>&1)"; then
    fail "The push to $branch was rejected: $(printf '%s' "$out" | one_line)"
  fi
fi
holds=1

# 8. The update issue (T9, design §7.2).
issue_fail() { # MESSAGE
  write_summary "The update issue could not be written; open the pull request with the link above."
  fail "$1 $branch was pushed; the job summary holds the link to open the pull request."
}
if ! gh api --paginate --slurp "repos/$GITHUB_REPOSITORY/issues?state=open&per_page=100" > "$work/issues.json" \
  2> "$work/gh.err"; then
  issue_fail "The open issues could not be listed: $(one_line < "$work/gh.err")."
fi
if ! number="$(python3 "$compare" find-issue < "$work/issues.json" 2> "$work/gh.err")"; then
  issue_fail "The open issues could not be read: $(one_line < "$work/gh.err")."
fi
if [ -n "$number" ]; then
  closes="\`Closes #$number\`"
else
  closes="\`Closes #\` and this issue's number"
fi
body="$work/issue.md"
{
  echo "$marker"
  cat "$work/out/report.md"
  echo
  for key in $keys; do
    if [ "$(get "$key" state)" = failed ]; then
      echo "**The $(get "$key" label) could not be checked in this run** (see the run below); it is not part of this update."
      echo
    fi
  done
  echo "**Next step:** someone other than the code owner who will approve it, for example another maintainer or a coding agent, [opens the pull request]($compare_url) from the branch \`$branch\`; GitHub fills in the commit subject as its title. A pull request's author cannot approve it, so a code owner who opens it cannot merge it. Write $closes into the pull request's description, or close this issue after the merge. A code owner reviews the entries, approves once CI is green, and merges it."
  echo
  if [ "$recreated" -eq 1 ]; then
    echo "The branch was deleted and pushed anew with this update. A pull request opened from it before was closed by that; open a new one with the link above."
    echo
  fi
  echo "Workflow run: $run_url"
} > "$body"
if [ -n "$number" ]; then
  set -- --method PATCH "repos/$GITHUB_REPOSITORY/issues/$number"
else
  set -- --method POST "repos/$GITHUB_REPOSITORY/issues"
fi
if ! issue_url="$(gh api "$@" -f title="$subject" -F body=@"$body" --jq .html_url 2> "$work/gh.err")"; then
  issue_url=""
  issue_fail "The update issue could not be written: $(one_line < "$work/gh.err")."
fi

# 9. The summary.
if [ "$recreated" -eq 1 ]; then
  outcome="$branch was deleted and pushed anew with this update; the issue has the current entries."
else
  outcome="Pushed $commit to $branch."
fi
echo "::notice::$outcome Issue: $issue_url"
finish "$outcome"
