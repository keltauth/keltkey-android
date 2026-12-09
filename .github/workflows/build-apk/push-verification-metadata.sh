#!/usr/bin/env bash
# The job push verification metadata (dependency-verification M10, M11, T9, design §6.3; test-app-verification M1,
# T2): pushes the verification metadata artifact of a Dependabot pull request's run, the three metadata files, as one
# commit to deps-verify/‹Dependabot's branch›. Runs no code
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
# The three metadata files, under their repository paths in the artifact and in the commit.
files='gradle/verification-metadata.xml
tools/test-apps/probe/gradle/verification-metadata.xml
tools/test-apps/slot-occupier/gradle/verification-metadata.xml'
# Every entry the artifact may hold: the three files and their folders, sorted as find | sort prints them.
artifact_entries='./gradle
./gradle/verification-metadata.xml
./tools
./tools/test-apps
./tools/test-apps/probe
./tools/test-apps/probe/gradle
./tools/test-apps/probe/gradle/verification-metadata.xml
./tools/test-apps/slot-occupier
./tools/test-apps/slot-occupier/gradle
./tools/test-apps/slot-occupier/gradle/verification-metadata.xml'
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

# 3. The artifact as data: exactly the three metadata files under their repository paths, each a regular file of at
# most 16 MiB, and no other entry.
[ -d "$artifact" ] && [ ! -L "$artifact" ] || fail "The artifact folder is missing."
entries="$(cd "$artifact" && find . -mindepth 1 | sort)"
[ "$entries" = "$artifact_entries" ] ||
  fail "The artifact must hold exactly the three verification metadata files under their repository paths, and nothing else."
for path in $files; do
  [ -f "$artifact/$path" ] && [ ! -L "$artifact/$path" ] || fail "$path in the artifact is not a regular file."
  [ "$(wc -c < "$artifact/$path" | tr -d ' ')" -le 16777216 ] || fail "$path in the artifact is larger than 16 MiB."
done

# 4. Dependabot's branch must still point at the run's head commit.
if ! remote="$(g ls-remote origin "refs/heads/$HEAD_REF")"; then fail "git ls-remote failed for Dependabot's branch."; fi
if [ "${remote%%[[:space:]]*}" != "$HEAD_SHA" ]; then
  notice "Dependabot's branch has moved on; the run for its new head commit pushes instead."
  exit 0
fi

# 5. The files of Dependabot's head commit. A test app's file it lacks is compared against the allowed head (the head
# of its gradle/verification-metadata.xml, which the same comparison checks) with an empty <components>.
g fetch --quiet origin "$HEAD_SHA" || fail "git fetch of Dependabot's head commit failed."
previous="$(mktemp "${RUNNER_TEMP:-${TMPDIR:-/tmp}}/verification-metadata-previous.XXXXXX")"
root_previous="$(mktemp "${RUNNER_TEMP:-${TMPDIR:-/tmp}}/verification-metadata-root.XXXXXX")"
index="$(mktemp "${RUNNER_TEMP:-${TMPDIR:-/tmp}}/verification-metadata-index.XXXXXX")"
trap 'rm -f "$previous" "$root_previous" "$index"' EXIT
g show "$HEAD_SHA:gradle/verification-metadata.xml" > "$root_previous" 2> /dev/null \
  || fail "Dependabot's head commit has no gradle/verification-metadata.xml."

# 6. The comparison of each file (design §5.3): any refusal refuses the artifact; it is pushed when one file adds
# entries.
result=""
refused=""
accepted=0
for path in $files; do
  if [ "$path" = gradle/verification-metadata.xml ]; then
    cp "$root_previous" "$previous"
  elif ! g show "$HEAD_SHA:$path" > "$previous" 2> /dev/null; then
    { sed -n '1,/^   <components>$/p' "$root_previous"; printf '   </components>\n</verification-metadata>\n'; } > "$previous"
  fi
  status=0
  out="$("$compare" "$previous" "$artifact/$path")" || status=$?
  case "$status" in
    0) ;;
    10)
      accepted=1
      result="$result$(printf '%s\n' "$out" | sed "s#^#$path: #")"$'\n' ;;
    *)
      refused="$refused$(printf '%s\n' "$out" | sed "s#^#$path: #")"$'\n' ;;
  esac
done
if [ -n "$refused" ]; then
  reasons="$(printf '%s' "$refused" | grep -c . || true)"
  {
    echo "Refused (dependency-verification M5):"
    echo
    printf '%s' "$refused" | sed 's/^/- /'
  } >> "$summary"
  fail "The verification metadata artifact was refused: $reasons reasons. See the job summary."
fi
if [ "$accepted" -eq 0 ]; then
  notice "The verification metadata files are already current on Dependabot's branch."
  exit 0
fi

# 7. The tree: Dependabot's head commit with only the three metadata files replaced.
rm -f "$index"
GIT_INDEX_FILE="$index" g read-tree "$HEAD_SHA"
for path in $files; do
  blob="$(g hash-object -w "$artifact/$path")"
  GIT_INDEX_FILE="$index" g update-index --add --cacheinfo "100644,$blob,$path"
done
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
    elif [ -n "$(grep -vxF "$files" <<< "$changed" || true)" ]; then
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
  printf '%s' "$result" | sed 's/^/- /'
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
