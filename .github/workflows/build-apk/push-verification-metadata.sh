#!/usr/bin/env bash
# The job push verification metadata (dependency-verification M10, M11, T9, design §6.3): pushes the verification
# metadata artifact of a Dependabot pull request's run as one commit to deps-verify/‹Dependabot's branch›. Runs no code
# of the pull request and no Gradle: it treats the artifact as data, decides with compare-verification-metadata.sh of
# the same checkout (the pull request's base commit in CI), builds the commit with git plumbing and never force-pushes.
# It creates no pull request; the job summary links to opening one.
#
# Inputs: GH_TOKEN, GITHUB_REPOSITORY, GITHUB_RUN_ID, GITHUB_SERVER_URL, GITHUB_STEP_SUMMARY, RUNNER_TEMP, BASE_REF,
# HEAD_SHA, HEAD_REF, PR_NUMBER. For the test only: REPO_DIR (default: the clone this script lies in, three folders
# above it) and ARTIFACT_DIR (if set, the download is skipped and that folder is used).
set -euo pipefail
export LC_ALL=C

here="$(cd "$(dirname "$0")" && pwd)"
compare="$here/../../../docs/scripts/compare-verification-metadata.sh"
REPO_DIR="${REPO_DIR:-$(cd "$here/../../.." && pwd)}"
summary="${GITHUB_STEP_SUMMARY:-/dev/stdout}"
file=gradle/verification-metadata.xml
bot_name='github-actions[bot]'
bot_email='41898282+github-actions[bot]@users.noreply.github.com'
export GIT_AUTHOR_NAME="$bot_name" GIT_AUTHOR_EMAIL="$bot_email" GIT_COMMITTER_NAME="$bot_name" \
  GIT_COMMITTER_EMAIL="$bot_email"

g() { git -C "$REPO_DIR" "$@"; }
fail() { echo "::error::$1"; exit 1; }
notice() { echo "::notice::$1"; echo "$1" >> "$summary"; }

# 1. The inputs.
[[ "${HEAD_SHA:-}" =~ ^[0-9a-f]{40}$ ]] || fail "HEAD_SHA is not a full commit SHA."
[[ "${HEAD_REF:-}" =~ ^dependabot/[A-Za-z0-9._/-]+$ ]] || fail "HEAD_REF is not a Dependabot branch."
g check-ref-format "refs/heads/deps-verify/$HEAD_REF" || fail "HEAD_REF is not a valid branch name."
g check-ref-format "refs/heads/${BASE_REF:-}" || fail "BASE_REF is not a valid branch name."
[[ "${PR_NUMBER:-}" =~ ^[0-9]+$ ]] || fail "PR_NUMBER is not a number."
[[ "${GITHUB_RUN_ID:-}" =~ ^[0-9]+$ ]] || fail "GITHUB_RUN_ID is not a number."
branch="deps-verify/$HEAD_REF"
target="refs/heads/$branch"

# 2. The artifact of this run.
if [ -n "${ARTIFACT_DIR:-}" ]; then
  artifact="$ARTIFACT_DIR"
else
  artifact="$RUNNER_TEMP/artifact"
  if ! out="$(gh run download "$GITHUB_RUN_ID" --repo "$GITHUB_REPOSITORY" --name verification-metadata \
    --dir "$artifact" 2>&1)"; then
    fail "The artifact verification-metadata could not be downloaded: ${out//$'\n'/ }"
  fi
fi

# 3. The artifact as data: exactly one regular file verification-metadata.xml of at most 16 MiB.
[ -d "$artifact" ] || fail "The artifact folder is missing."
entries="$(find "$artifact" -mindepth 1 -maxdepth 1 | wc -l | tr -d ' ')"
[ "$entries" -eq 1 ] || fail "The artifact must hold exactly one file, verification-metadata.xml; it holds $entries entries."
new="$artifact/verification-metadata.xml"
[ -f "$new" ] && [ ! -L "$new" ] || fail "The artifact must hold exactly one regular file, verification-metadata.xml."
[ "$(wc -c < "$new" | tr -d ' ')" -le 16777216 ] || fail "verification-metadata.xml in the artifact is larger than 16 MiB."

# 4. Dependabot's branch must still point at the run's head commit.
if ! remote="$(g ls-remote origin "refs/heads/$HEAD_REF")"; then fail "git ls-remote failed for Dependabot's branch."; fi
if [ "${remote%%[[:space:]]*}" != "$HEAD_SHA" ]; then
  notice "Dependabot's branch has moved on; the run for its new head commit pushes instead."
  exit 0
fi

# 5. The file of Dependabot's head commit.
g fetch --quiet origin "$HEAD_SHA" || fail "git fetch of Dependabot's head commit failed."
previous="$(mktemp "${RUNNER_TEMP:-${TMPDIR:-/tmp}}/verification-metadata-previous.XXXXXX")"
index="$(mktemp "${RUNNER_TEMP:-${TMPDIR:-/tmp}}/verification-metadata-index.XXXXXX")"
trap 'rm -f "$previous" "$index"' EXIT
g show "$HEAD_SHA:$file" > "$previous" 2> /dev/null \
  || fail "Dependabot's head commit has no gradle/verification-metadata.xml."

# 6. The comparison (design §5.3).
status=0
result="$("$compare" "$previous" "$new")" || status=$?
case "$status" in
  0)
    notice "verification-metadata.xml is already current on Dependabot's branch."
    exit 0 ;;
  10) ;;
  *)
    reasons="$(printf '%s\n' "$result" | grep -c . || true)"
    {
      echo "Refused (dependency-verification M5):"
      echo
      printf '%s\n' "$result" | sed 's/^/- /'
    } >> "$summary"
    fail "The verification metadata artifact was refused: $reasons reasons. See the job summary." ;;
esac

# 7. The tree: Dependabot's head commit with only the metadata file replaced.
rm -f "$index"
blob="$(g hash-object -w "$new")"
GIT_INDEX_FILE="$index" g read-tree "$HEAD_SHA"
GIT_INDEX_FILE="$index" g update-index --cacheinfo "100644,$blob,$file"
tree="$(GIT_INDEX_FILE="$index" g write-tree)"

# 8. The branch.
if ! remote="$(g ls-remote origin "$target")"; then fail "git ls-remote failed for $branch."; fi
tip="${remote%%[[:space:]]*}"
recreate=0
parents=(-p "$HEAD_SHA")
if [ -n "$tip" ]; then
  g fetch --quiet origin "$tip" || fail "git fetch of $branch failed."
  made_by_job=1
  [ "$(g log -1 --format=%ae "$tip")" = "$bot_email" ] || made_by_job=0
  tip_head="$(g log -1 --format='%(trailers:key=Dependabot-Head,valueonly)' "$tip" | tr -d '[:space:]')"
  [[ "$tip_head" =~ ^[0-9a-f]{40}$ ]] || made_by_job=0
  if [ "$made_by_job" -eq 1 ]; then
    if ! changed="$(g diff --no-renames --name-only "$tip_head" "$tip" 2> /dev/null)"; then
      made_by_job=0
    elif [ -n "$changed" ] && [ "$changed" != "$file" ]; then
      made_by_job=0
    fi
  fi
  if [ "$made_by_job" -eq 0 ]; then
    fail "$branch has a commit this workflow did not create; it is left unchanged. Update it with docs/scripts/update-verification-metadata.sh, or delete the branch so the next run recreates it."
  fi
  if [ "$(g rev-parse "$tip^{tree}")" = "$tree" ]; then
    notice "$branch is up to date."
    exit 0
  fi
  if g diff --no-renames --name-only "$tip" "$tree" | grep -q '^\.github/workflows/'; then
    # GITHUB_TOKEN cannot push a commit that changes a workflow file, so the branch is recreated (M11).
    recreate=1
  else
    parents=(-p "$tip")
    g merge-base --is-ancestor "$HEAD_SHA" "$tip" || parents+=(-p "$HEAD_SHA")
  fi
fi

# 9. The commit.
commit="$(g commit-tree "$tree" "${parents[@]}" <<EOF
build(deps): verification metadata for $HEAD_REF

Adds the checksums that Dependabot's update needs (spec dependency-verification).

Dependabot-Head: $HEAD_SHA
Dependabot-PR: #$PR_NUMBER
Workflow-Run: $GITHUB_SERVER_URL/$GITHUB_REPOSITORY/actions/runs/$GITHUB_RUN_ID
EOF
)"

# 10. The push, never forced: a new branch, or a fast-forward because the old tip is a parent.
if [ "$recreate" -eq 1 ]; then
  if ! out="$(g push --quiet origin --delete "$target" 2>&1)"; then
    fail "$branch could not be deleted for its recreation: ${out//$'\n'/ }"
  fi
  if ! out="$(g push --quiet origin "$commit:$target" 2>&1)"; then
    fail "$branch was deleted but not recreated: ${out//$'\n'/ }. Re-run this job; it creates the branch anew."
  fi
else
  if ! out="$(g push --quiet origin "$commit:$target" 2>&1)"; then
    fail "The push to $branch was rejected: ${out//$'\n'/ }"
  fi
fi

# 11. The summary.
{
  echo "### Verification metadata pushed to \`$branch\`"
  echo
  printf '%s\n' "$result" | sed 's/^/- /'
  echo
  echo "[Open a pull request]($GITHUB_SERVER_URL/$GITHUB_REPOSITORY/compare/$BASE_REF...$branch?expand=1)"
  echo
  if [ "$recreate" -eq 1 ]; then
    echo "$branch was deleted and pushed anew, because main's workflow files changed and GITHUB_TOKEN cannot push that change as an update. Deleting the branch closed any pull request opened from it. Open a new one with the link."
  elif [ -n "$tip" ]; then
    echo "If a pull request from this branch is already open, it now has this commit; GitHub holds its new runs until someone with write access selects *Approve workflows to run*, because the push was made with GITHUB_TOKEN."
  fi
} >> "$summary"
if [ "$recreate" -eq 1 ]; then
  echo "::notice::$branch was deleted and pushed anew, because main's workflow files changed. Open a new pull request with the link in the job summary."
else
  echo "::notice::Pushed $commit to $branch. Open the pull request with the link in the job summary."
fi
