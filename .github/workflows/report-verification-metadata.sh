#!/usr/bin/env bash
# Reports the result of docs/scripts/update-verification-metadata.sh --report DIR in the job verification metadata
# (dependency-verification M9, T7, design §6.1): sets the output changed, writes the job summary and fails on a refused
# update (M5). The diff goes only into the job summary, never into the log.
#
# Usage: .github/workflows/report-verification-metadata.sh DIR
# Inputs: GITHUB_OUTPUT, GITHUB_STEP_SUMMARY, GITHUB_REPOSITORY, PR_AUTHOR, HEAD_REF, HEAD_REPO.
set -euo pipefail
export LC_ALL=C

if [ "$#" -ne 1 ]; then
  echo "usage: .github/workflows/report-verification-metadata.sh DIR"
  exit 2
fi
dir="$1"
summary="${GITHUB_STEP_SUMMARY:-/dev/stdout}"
output="${GITHUB_OUTPUT:-/dev/null}"
result="$(cat "$dir/result" 2> /dev/null || true)"

# The diff as a fenced block: the fence is one backtick longer than the longest backtick run in it (at least three),
# and the diff is cut after 3,000 lines or 900 KiB at a line boundary, which keeps the summary under GitHub's 1 MiB.
fenced_diff() {
  local kept rest fence
  kept="$(mktemp "${RUNNER_TEMP:-${TMPDIR:-/tmp}}/verification-metadata-diff.XXXXXX")"
  rest="$(awk -v kept="$kept" '
    BEGIN { max = 2; bytes = 0; n = 0; cut = 0 }
    {
      if (!cut && (n >= 3000 || bytes + length($0) + 1 > 921600)) cut = 1
      if (cut) { more++; next }
      n++; bytes += length($0) + 1
      print > kept
      s = $0
      while (match(s, /`+/)) { if (RLENGTH > max) max = RLENGTH; s = substr(s, RSTART + RLENGTH) }
    }
    END { close(kept); printf "%d %d\n", max + 1, more + 0 }
  ' "$dir/diff.txt")"
  fence="$(printf "%${rest%% *}s" '' | tr ' ' '`')"
  echo "${fence}diff"
  cat "$kept"
  echo "$fence"
  if [ "${rest##* }" -gt 0 ]; then
    echo
    echo "… ${rest##* } more lines; download the artifact verification-metadata."
  fi
  rm -f "$kept"
}

case "$result" in
  unchanged)
    echo "changed=false" >> "$output"
    echo "verification-metadata.xml is current." >> "$summary"
    echo "::notice::verification-metadata.xml is current."
    ;;
  accepted)
    echo "changed=true" >> "$output"
    count="$(grep -c '^added ' "$dir/additions.txt" || true)"
    if [ "${PR_AUTHOR:-}" = "dependabot[bot]" ] && [[ "${HEAD_REF:-}" == dependabot/* ]] \
      && [ "${HEAD_REPO:-}" = "${GITHUB_REPOSITORY:-}" ]; then
      next_step="The job push verification metadata pushes it to a deps-verify branch."
    else
      next_step="Commit it, or run docs/scripts/update-verification-metadata.sh."
    fi
    {
      echo "### verification-metadata.xml is not current"
      echo
      sed 's/^/- /' "$dir/additions.txt"
      echo
      echo "The generated file is the artifact \`verification-metadata\`. $next_step"
      echo
      fenced_diff
    } >> "$summary"
    echo "::warning::verification-metadata.xml is not current: $count new checksums. See the job summary."
    ;;
  refused)
    echo "changed=true" >> "$output"
    count="$(grep -c . "$dir/reasons.txt" || true)"
    {
      echo "### Refused (dependency-verification M5):"
      echo
      sed 's/^/- /' "$dir/reasons.txt"
      echo
      fenced_diff
    } >> "$summary"
    echo "::error::The generated verification-metadata.xml was refused: $count reasons. See the job summary."
    exit 1
    ;;
  *)
    echo "::error::No result from the generation."
    exit 1
    ;;
esac
