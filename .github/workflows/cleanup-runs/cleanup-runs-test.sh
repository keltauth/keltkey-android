#!/usr/bin/env bash
# Tests cleanup-runs.sh and the options of cleanup-runs.yml (cleanup-keeps-reference-build M1, M3, M7, T3, T5) with a
# stub gh and a stub of the command that lists the reference builds. Runs in the job cleanup-runs of tests.yml, and by
# hand from any folder: .github/workflows/cleanup-runs/cleanup-runs-test.sh
# Every script run gets its own job summary and temporary files, and its output is captured, so nothing of the sample
# runs reaches the job's summary or annotations. It prints only "ok ‹case›" or "FAIL ‹case›".
set -euo pipefail
export LC_ALL=C

here="$(cd "$(dirname "$0")" && pwd)"
script="$here/cleanup-runs.sh"
workflow="$here/../cleanup-runs.yml"

top="$(mktemp -d "${TMPDIR:-/tmp}/cleanup-runs-test.XXXXXX")"
trap 'rm -rf "$top"' EXIT
unset GH_TOKEN GITHUB_TOKEN
mkdir "$top/bin"

OLD=2020-01-01T10:00:00Z
YOUNG=2999-01-01T10:00:00Z
run() { # id conclusion status created name branch
  local branch='"'"$6"'"'
  [[ "$6" == null ]] && branch=null
  printf '{"id":%s,"conclusion":"%s","status":"%s","created_at":"%s","run_number":%s,"html_url":"https://example.invalid/runs/%s","name":"%s","head_branch":%s}' \
    "$1" "$2" "$3" "$4" "$(( $1 % 1000 ))" "$1" "$5" "$branch"
}
{
  echo '{"workflow_runs":['
  run 1001 success completed "$OLD" build-apk main; echo ,
  run 1002 success completed "$OLD" build-apk other; echo ,
  run 2001 success completed "$OLD" tests main; echo ,
  run 3001 cancelled completed "$OLD" tests main; echo ,
  run 4001 failure completed "$OLD" tests main; echo ,
  run 5001 success in_progress "$OLD" build-apk main; echo ,
  run 6001 success completed "$YOUNG" build-apk main; echo ,
  run 7001 failure completed "$OLD" tests null
  echo ']}'
} > "$top/runs.json"

cat > "$top/bin/gh" <<'STUB'
#!/usr/bin/env bash
echo "$*" >> "$STUB_DIR/calls.log"
if [[ "$1" == api && "$2" == --paginate ]]; then
  cat "$STUB_DIR/runs.json"
elif [[ "$1" == api && "$2" == -X && "$3" == DELETE ]]; then
  id="${4##*/}"
  [[ "$id" == "${FAIL_ID:-}" ]] && exit 1
  echo "$id" >> "$STUB_DIR/deleted.log"
else
  echo "unexpected gh call: $*" >&2
  exit 2
fi
STUB
cat > "$top/reference.py" <<'STUB'
#!/usr/bin/env python3
import os, sys
open(os.path.join(os.environ["STUB_DIR"], "reference.ran"), "w").close()
if os.environ.get("STUB_FAIL"):
    sys.exit(1)
print(os.environ.get("STUB_IDS", ""))
STUB
chmod 755 "$top/bin/gh"
export STUB_DIR="$top" PATH="$top/bin:$PATH" REPO=keltauth/example MIN_AGE_DAYS=2 REFERENCE_BUILDS="$top/reference.py"

failures=0
code=0
# exec ‹env assignments...›: runs the script with a clean state; sets code, and leaves out.txt, summary.md,
# deleted.log, calls.log and reference.ran in $top.
exec_case() {
  rm -f "$top/out.txt" "$top/summary.md" "$top/deleted.log" "$top/calls.log" "$top/reference.ran"
  : > "$top/summary.md"
  code=0
  env -u DELETE_SUCCEEDED DELETE_ABORTED=false DELETE_FAILED=false GITHUB_STEP_SUMMARY="$top/summary.md" "$@" \
    "$script" > "$top/out.txt" 2>&1 || code=$?
}
deleted() { if [[ -f "$top/deleted.log" ]]; then sort "$top/deleted.log" | tr '\n' ' '; fi; }
has() { grep -qF -- "$2" "$1"; } # file text
check() { # case condition...
  local name="$1"; shift
  if "$@"; then echo "ok $name"; else echo "FAIL $name"; sed 's/^/    /' "$top/out.txt" 2> /dev/null || true; failures=$((failures + 1)); fi
}
eq() { [[ "$1" == "$2" ]] || { echo "    got '$1', want '$2'"; return 1; }; }
absent() { ! grep -qiF -- "$2" "$1"; } # file text

YES_KEEP="Yes, keep the reference builds"
YES_ALL="Yes, including the reference builds"

# 1
exec_case DELETE_SUCCEEDED=No
case1() { eq "$code" 0 && has "$top/out.txt" "No outcome selected" && [[ ! -e "$top/calls.log" && ! -e "$top/reference.ran" ]]; }
check "1 No, nothing selected" case1

# 2
exec_case DELETE_SUCCEEDED=No DELETE_FAILED=true
case2() { eq "$code" 0 && eq "$(deleted)" "4001 7001 " && absent "$top/summary.md" succeeded && absent "$top/summary.md" reference \
  && [[ ! -e "$top/reference.ran" ]]; }
check "2 No deletes no succeeded run" case2

# 3
exec_case DELETE_SUCCEEDED="$YES_KEEP" STUB_IDS=1001
case3() {
  eq "$code" 0 && eq "$(deleted)" "1002 2001 " && has "$top/out.txt" "Kept run 1001 (succeeded, $OLD, build-apk #1, branch main): a reference build" \
    && has "$top/out.txt" "Reference builds (kept): 1" \
    && has "$top/summary.md" "### Skipped: reference builds" \
    && has "$top/summary.md" '- build-apk run [#1](https://example.invalid/runs/1001), branch `main`, created `2020-01-01T10:00:00Z`' \
    && absent "$top/summary.md" "#1](https://example.invalid/runs/6001" && absent "$top/summary.md" "5001" \
    && absent "$top/summary.md" "None:"
}
check "3 Yes, keep the reference builds" case3

# 4
exec_case DELETE_SUCCEEDED="$YES_KEEP" STUB_IDS=6001
case4() { eq "$code" 0 && eq "$(deleted)" "1001 1002 2001 " && has "$top/summary.md" "None: no succeeded run that is old enough to delete is a reference build." \
  && absent "$top/summary.md" "These succeeded runs"; }
check "4 Yes, keep, no old reference build" case4

# 5
exec_case DELETE_SUCCEEDED="$YES_ALL" STUB_IDS=1001
case5() { eq "$code" 0 && eq "$(deleted)" "1001 1002 2001 " && [[ ! -e "$top/reference.ran" ]] && absent "$top/summary.md" reference; }
check "5 Yes, including the reference builds" case5

# 6
exec_case DELETE_SUCCEEDED="$YES_KEEP" STUB_FAIL=1
case6a() { eq "$code" 1 && has "$top/out.txt" "::error::Nothing was deleted, because the reference builds could not be listed." && [[ ! -e "$top/calls.log" ]]; }
check "6a Yes, keep, the listing fails" case6a
exec_case DELETE_SUCCEEDED="$YES_KEEP" STUB_IDS=abc
case6b() { eq "$code" 1 && has "$top/out.txt" "::error::Nothing was deleted: the list of reference builds holds a line that is not a run id: 'abc'" && [[ ! -e "$top/calls.log" ]]; }
check "6b Yes, keep, a line that is not an id" case6b

# 7
for value in true yes; do
  exec_case DELETE_SUCCEEDED="$value" DELETE_FAILED=true
  case7() { eq "$code" 1 && has "$top/out.txt" "::error::Delete succeeded runs must be \"No\", \"Yes, keep the reference builds\" or \"Yes, including the reference builds\", got '$value'" && [[ ! -e "$top/calls.log" ]]; }
  check "7 DELETE_SUCCEEDED=$value" case7
done
exec_case DELETE_FAILED=true
case7c() { eq "$code" 0 && eq "$(deleted)" "4001 7001 "; }
check "7 DELETE_SUCCEEDED unset" case7c

# 8
exec_case DELETE_SUCCEEDED="$YES_ALL" FAIL_ID=1002
case8() { eq "$code" 1 && has "$top/out.txt" "::warning::Could not delete run 1002" && eq "$(deleted)" "1001 2001 " && has "$top/summary.md" "1 run(s) could not be deleted"; }
check "8 a failed deletion" case8

# 9
exec_case DELETE_FAILED=true
case9() { eq "$code" 0 && eq "$(deleted)" "4001 7001 " && has "$top/out.txt" "Deleted run 7001 (failed, $OLD, tests)"; }
check "9 a null head_branch" case9

# 10
case10() {
  local input
  input="$(sed -n '/^      succeeded:/,/^      aborted:/p' "$workflow")"
  grep -qF '        type: choice' <<< "$input" && grep -qF '        default: "No"' <<< "$input" \
    && eq "$(grep -F -- '          - "' <<< "$input" | tr -d ' ')" "$(printf '%s\n' '-"No"' '-"Yes,keepthereferencebuilds"' '-"Yes,includingthereferencebuilds"')" \
    && grep -qF "\"$YES_KEEP\")" "$script" && grep -qF "\"$YES_ALL\")" "$script"
}
check "10 the workflow's options" case10

exit $(( failures > 0 ))
