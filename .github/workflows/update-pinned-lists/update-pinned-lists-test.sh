#!/usr/bin/env bash
# Tests compare-pinned-lists.py and update-pinned-lists.sh (pinned-list-updates T12, design §9) with inline sample
# files, a local bare repository as origin (cloned like the job does: no checkout, blobs on demand) and stub curl and
# gh commands. Runs in the job pinned-lists of tests.yml, and by hand from any folder:
# .github/workflows/update-pinned-lists/update-pinned-lists-test.sh
# Every script run gets its own job summary, temporary folder and GITHUB_* values, and its output is captured, so
# nothing of the sample runs reaches the job's summary or annotations. It prints only "ok ‹case›" or "FAIL ‹case›".
set -euo pipefail
export LC_ALL=C

here="$(cd "$(dirname "$0")" && pwd)"
update="$here/update-pinned-lists.sh"
compare="$here/compare-pinned-lists.py"

python3 --version
if command -v gh > /dev/null 2>&1; then
  gh_version="$(gh --version 2> /dev/null || true)"
  printf '%s\n' "${gh_version%%$'\n'*}"
else
  echo "gh: not installed"
fi

outer_summary="${GITHUB_STEP_SUMMARY:-}"
outer_cksum=""
if [ -n "$outer_summary" ] && [ -f "$outer_summary" ]; then outer_cksum="$(cksum < "$outer_summary")"; fi

top="$(mktemp -d "${TMPDIR:-/tmp}/update-pinned-lists-test.XXXXXX")"
trap 'rm -rf "$top"' EXIT
unset GH_TOKEN GITHUB_TOKEN
export GIT_CONFIG_NOSYSTEM=1 HOME="$top/home" STUB_DIR="$top"
mkdir "$HOME"
git config --global init.defaultBranch main
git config --global protocol.file.allow always
git config --global user.name person
git config --global user.email person@example.invalid
token="$(od -An -N16 -tx1 /dev/urandom | tr -d ' \n')"
failures=0
n=0

# --- Stubs ----------------------------------------------------------------------------------------------------------

mkdir "$top/bin"
export PATH="$top/bin:$PATH"
cat > "$top/bin/curl" <<'EOF'
#!/usr/bin/env bash
# Writes the fixture named after the URL's last path segment from $DOWNLOADS to --output, or fails like curl on a 404.
set -eu
printf '%s\n' "$*" >> "$STUB_DIR/curl.log"
output=""
url=""
while [ $# -gt 0 ]; do
  case "$1" in
    --output) output="$2"; shift 2 ;;
    --proto|--proto-redir|--max-time|--retry|--retry-delay|--max-filesize) shift 2 ;;
    *) url="$1"; shift ;;
  esac
done
if [ -f "$DOWNLOADS/${url##*/}" ]; then
  cp "$DOWNLOADS/${url##*/}" "$output"
else
  echo "curl: (22) The requested URL returned error: 404" >&2
  exit 22
fi
EOF
cat > "$top/bin/gh" <<'EOF'
#!/usr/bin/env bash
# Records every call and the last -F body=@file; prints $GH_ISSUES for the issue list, an issue URL for POST and PATCH.
set -eu
printf '%s\n' "$*" >> "$STUB_DIR/gh.log"
if [ "${GH_STUB_FAIL:-0}" = 1 ]; then
  echo "HTTP 403: Resource not accessible by integration" >&2
  exit 1
fi
method=GET
endpoint=""
while [ $# -gt 0 ]; do
  case "$1" in
    --method) method="$2"; shift 2 ;;
    -F) case "$2" in body=@*) cp "${2#body=@}" "$STUB_DIR/gh-body" ;; esac; shift 2 ;;
    -f|--jq) shift 2 ;;
    api|--paginate|--slurp) shift ;;
    *) endpoint="$1"; shift ;;
  esac
done
case "$method" in
  POST) echo "https://github.com/o/r/issues/42" ;;
  PATCH) echo "https://github.com/o/r/issues/${endpoint##*/}" ;;
  *) cat "${GH_ISSUES:-$STUB_DIR/issues-none.json}" ;;
esac
EOF
chmod +x "$top/bin/curl" "$top/bin/gh"
echo '[[]]' > "$top/issues-none.json"

# --- Assertions -----------------------------------------------------------------------------------------------------

log="$top/log"
begin() { case_name="$1"; case_failed=0; : > "$top/why"; : > "$log"; summary=""; }
check() { # DESCRIPTION COMMAND...
  local what="$1"
  shift
  if ! "$@"; then
    case_failed=1
    echo "expected: $what" >> "$top/why"
  fi
}
end() {
  if [ "$case_failed" -eq 0 ]; then
    echo "ok $case_name"
    return 0
  fi
  failures=$((failures + 1))
  echo "FAIL $case_name"
  echo "::stop-commands::$token"
  cat "$top/why"
  echo "output:"
  cat "$log"
  if [ -n "$summary" ] && [ -f "$summary" ]; then
    echo "summary:"
    cat "$summary"
  fi
  echo "::$token::"
}
eq() { [ "$1" = "$2" ]; }
has() { grep -qF -- "$2" "$1"; }
lacks() { ! grep -qF -- "$2" "$1"; }

# --- Sample files ---------------------------------------------------------------------------------------------------

fx="$top/fixtures"
mkdir "$fx"
fp() { # HEX_DIGIT: a fingerprint of 32 equal bytes
  local out="$1$1" i=1
  while [ "$i" -lt 32 ]; do out="$out:$1$1"; i=$((i + 1)); done
  printf '%s' "$out"
}
FA1="$(fp A)" FA2="$(fp B)" FB="$(fp C)" FC="$(fp D)" FN="$(fp E)" FX="$(fp F)"
entry() { # PACKAGE SIGNATURE...: an android entry; a SIGNATURE is BUILD=FINGERPRINT, an empty BUILD omits the key
  local package="$1" s sep=""
  shift
  printf '    {\n      "type": "android",\n      "info": {\n        "package_name": "%s",\n        "signatures": [' \
    "$package"
  for s in "$@"; do
    printf '%s\n          {' "$sep"
    if [ -n "${s%%=*}" ]; then printf '\n            "build": "%s",' "${s%%=*}"; fi
    printf '\n            "cert_fingerprint_sha256": "%s"\n          }' "${s#*=}"
    sep=","
  done
  printf '\n        ]\n      }\n    }'
}
browser_list() { # ENTRY...
  local e sep=""
  printf '{\n  "apps": ['
  for e in "$@"; do printf '%s\n%s' "$sep" "$e"; sep=","; done
  printf '\n  ]\n}\n'
}
chrome="$(entry com.android.chrome "release=$FA1" "userdebug=$FA2")"
beta="$(entry com.chrome.beta "release=$FB")"
firefox="$(entry org.mozilla.firefox "release=$FC")"
added="$(entry org.znew.browser "release=$FN")"
web='    {
      "type": "web",
      "info": {
        "site": "https://example.com"
      }
    }'
browser_list "$chrome" "$beta" "$firefox" > "$fx/browser-base.json"
browser_list "$chrome" "$beta" > "$fx/browser-removed.json"
browser_list "$chrome" "$beta" "$(entry org.mozilla.firefox "release=$FX")" > "$fx/browser-fingerprint.json"
browser_list "$chrome" "$beta" "$firefox" "$added" > "$fx/browser-added.json"
browser_list "$chrome" "$(entry com.chrome.beta "userdebug=$FB")" "$firefox" > "$fx/browser-userdebug.json"
browser_list "$chrome" "$(entry com.chrome.beta "=$FB")" "$firefox" > "$fx/browser-no-build.json"
browser_list "$(entry com.android.chrome "release=$FA1" "release=$FA2")" "$beta" "$firefox" > "$fx/browser-release.json"
browser_list "$chrome" "$beta" "$firefox" "$web" > "$fx/browser-web.json"
browser_list "$chrome" "$beta" "$(entry org.mozilla.firefox "release=$FC" "userdebug=$FC")" > "$fx/browser-both.json"
browser_list "$chrome" "$beta" "$(entry org.mozilla.firefox "userdebug=$FC")" > "$fx/browser-both-lost.json"

psl_list() { # ICANN_LINES PRIVATE_LINES
  printf '%s\n' "// This Source Code Form is subject to the terms of the Mozilla Public" \
    "// License, v. 2.0. If a copy of the MPL was not distributed with this" \
    "// file, You can obtain one at https://mozilla.org/MPL/2.0/." "" \
    "// ===BEGIN ICANN DOMAINS===" "" "$1" "" "// ===END ICANN DOMAINS===" "" \
    "// ===BEGIN PRIVATE DOMAINS===" "" "$2" "" "// ===END PRIVATE DOMAINS==="
}
icann=$'// com\ncom\n// uk\nuk\nco.uk\n*.ck\n!www.ck'
private=$'// Example\nexample.net\nblogspot.com'
psl_list "$icann" "$private" > "$fx/psl-base.dat"
psl_list "$icann"$'\nznew1.example' "$private" > "$fx/psl-added.dat"
psl_list "$icann"$'\nznew1.example\nznew2.example' "$private" > "$fx/psl-added2.dat"
psl_list "$icann" "$private"$'\nznew-private.example' > "$fx/psl-added-private.dat"
psl_list "$icann"$'\n!city.ck' "$private" > "$fx/psl-exception.dat"
psl_list $'// com\ncom\n// uk\nuk\n*.ck\n!www.ck' "$private" > "$fx/psl-removed.dat"
psl_list $'// com, changed\ncom\n\n// uk\nuk\nco.uk\n*.ck\n!www.ck' "$private" > "$fx/psl-comment.dat"
psl_list $'// com\ncom extra text\n// uk\nuk\nco.uk\t# a tab\n*.ck\n!www.ck' "$private" > "$fx/psl-after-space.dat"
psl_list "$icann"$'\nexample.net' $'// Example\nblogspot.com' > "$fx/psl-moved.dat"
psl_list "$icann"$'\na````b.example' "$private" > "$fx/psl-backticks.dat"
many="$icann"
i=1
while [ "$i" -le 5000 ]; do many="$many"$'\n'"zmany$i.example"; i=$((i + 1)); done
psl_list "$many" "$private" > "$fx/psl-many.dat"

# --- Classification -------------------------------------------------------------------------------------------------

# classify NAME ARGUMENTS...: compare-pinned-lists.py compare; sets status, out, class and subject.
classify() {
  begin "$1"
  shift
  n=$((n + 1))
  out="$top/compare-$n"
  status=0
  python3 "$compare" compare "$out" --run-url https://github.com/o/r/actions/runs/1 "$@" > "$log" 2>&1 || status=$?
  class="$(cat "$out/class" 2> /dev/null || true)"
  subject="$(sed -n 1p "$out/message" 2> /dev/null || true)"
  check "exit 0" eq "$status" 0
}
b() { printf '%s' "$fx/browser-$1.json"; }
p() { printf '%s' "$fx/psl-$1.dat"; }

classify "both lists identical" --browser "$(b base)" "$(b base)" --psl "$(p base)" "$(p base)"
check "class none" eq "$class" none
check "empty message" eq "$(wc -c < "$out/message" | tr -d ' ')" 0
check "empty report" eq "$(wc -c < "$out/report.md" | tr -d ' ')" 0
end

classify "a browser entry removed" --browser "$(b base)" "$(b removed)"
check "class critical" eq "$class" critical
check "subject" eq "$subject" "CRITICAL: Update the privileged-browser list"
check "the removed pair" has "$out/message" $'Removed (package name, SHA-256 certificate fingerprint):\n'"- org.mozilla.firefox $FC"
check "the class line" has "$out/report.md" "**CRITICAL**: a browser package loses a certificate fingerprint"
end

classify "a fingerprint changed" --browser "$(b base)" "$(b fingerprint)"
check "class critical" eq "$class" critical
check "the old pair removed" has "$out/message" "- org.mozilla.firefox $FC"
check "the new pair added" has "$out/message" "- org.mozilla.firefox $FX"
check "both lists" has "$out/message" "Added (package name, SHA-256 certificate fingerprint):"
end

classify "a browser entry added" --browser "$(b base)" "$(b added)"
check "class normal" eq "$class" normal
check "subject" eq "$subject" "Update the privileged-browser list"
check "the added pair" has "$out/message" "- org.znew.browser $FN"
check "no removed list" lacks "$out/message" "Removed"
check "no class line" lacks "$out/report.md" "**"
end

classify "a build changed from release to userdebug" --browser "$(b base)" "$(b userdebug)"
check "class critical" eq "$class" critical
check "the userdebug-only pair" has "$out/message" $'Now userdebug only (refused on production phones):\n'"- com.chrome.beta $FB"
check "no removed list" lacks "$out/message" "Removed"
check "no added list" lacks "$out/message" "Added"
end

classify "a build removed" --browser "$(b base)" "$(b no-build)"
check "class normal" eq "$class" normal
check "no pair changed" has "$out/message" "No pair changed; only other parts of the file changed."
end

classify "a build changed from userdebug to release" --browser "$(b base)" "$(b release)"
check "class normal" eq "$class" normal
check "no pair changed" has "$out/message" "No pair changed; only other parts of the file changed."
end

classify "an entry of another type added" --browser "$(b base)" "$(b web)"
check "class normal" eq "$class" normal
check "no pair changed" has "$out/message" "No pair changed; only other parts of the file changed."
end

classify "a pair loses its release signature entry" --browser "$(b both)" "$(b both-lost)"
check "class critical" eq "$class" critical
check "the userdebug-only pair" has "$out/message" $'Now userdebug only (refused on production phones):\n'"- org.mozilla.firefox $FC"
end

for variant in added added-private exception; do
  classify "a rule added ($variant)" --psl "$(p base)" "$(p "$variant")"
  check "class important" eq "$class" important
  check "subject" eq "$subject" "IMPORTANT: Update the Public Suffix List"
  check "the added rules" has "$out/message" "Added rules:"
  check "the class line" has "$out/report.md" "**IMPORTANT**: new public suffixes"
  end
done

classify "a rule removed" --psl "$(p base)" "$(p removed)"
check "class normal" eq "$class" normal
check "subject" eq "$subject" "Update the Public Suffix List"
check "the removed rule" has "$out/message" $'Removed rules:\n- co.uk'
end

for variant in comment after-space moved; do
  classify "no rule changed ($variant)" --psl "$(p base)" "$(p "$variant")"
  check "class normal" eq "$class" normal
  check "no rule changed" has "$out/message" "No rule changed; only other parts of the file changed."
  end
done

classify "browser entry removed and rule added" --browser "$(b base)" "$(b removed)" --psl "$(p base)" "$(p added)"
check "class critical" eq "$class" critical
expected="CRITICAL: Update the privileged-browser list and the Public Suffix List

Privileged-browser list (app/src/main/res/raw/privileged_apps.json):
Removed (package name, SHA-256 certificate fingerprint):
- org.mozilla.firefox $FC

Public Suffix List (app/src/main/res/raw/public_suffix_list.dat):
Added rules:
- znew1.example

Workflow-Run: https://github.com/o/r/actions/runs/1"
check "the message" eq "$(cat "$out/message")" "$expected"
end

classify "browser entry added and rule added" --browser "$(b base)" "$(b added)" --psl "$(p base)" "$(p added)"
check "class important" eq "$class" important
check "subject" eq "$subject" "IMPORTANT: Update the privileged-browser list and the Public Suffix List"
end

classify "browser entry added and rule removed" --browser "$(b base)" "$(b added)" --psl "$(p base)" "$(p removed)"
check "class normal" eq "$class" normal
check "subject" eq "$subject" "Update the privileged-browser list and the Public Suffix List"
end

classify "one list unchanged" --browser "$(b base)" "$(b base)" --psl "$(p base)" "$(p added)"
check "subject" eq "$subject" "IMPORTANT: Update the Public Suffix List"
check "no browser section" lacks "$out/message" "Privileged-browser list"
check "the browser list unchanged in the report" has "$out/report.md" $'### Privileged-browser list\n\nUnchanged.'
end

classify "a report over 60,000 characters" --psl "$(p base)" "$(p many)"
check "report at most 60,000 characters" python3 -c 'import sys; sys.exit(len(open(sys.argv[1], encoding="utf-8").read()) > 60000)' "$out/report.md"
check "cut" grep -qE '^… and [0-9]+ more$' "$out/report.md"
check "the closing sentence" has "$out/report.md" "*The report is cut here; the commit message on \`list-update/pinned-lists\` lists every entry.*"
check "the message is complete" has "$out/message" "- zmany5000.example"
check "the message is complete" has "$out/message" "- zmany1.example"
end

classify "an entry with backticks" --psl "$(p base)" "$(p backticks)"
check "a longer fence" has "$out/report.md" $'`````text\n- a````b.example\n`````'
end

# --- Malformed input ------------------------------------------------------------------------------------------------

S=SENTINEL-7f3a
# malformed NAME KIND REASON: checks the file $top/bad.
malformed() {
  begin "malformed: $1"
  status=0
  python3 "$compare" check "$2" "$top/bad" > "$log" 2>&1 || status=$?
  check "exit 1" eq "$status" 1
  check "the reason" has "$log" "$3"
  check "no content in the output" lacks "$log" "$S"
  end
}
bad() { cat > "$top/bad"; }

{ printf '{"x": "%s"}' "$S"; head -c 1048577 /dev/zero | tr '\0' ' '; } | bad
malformed "browser list over 1 MiB" browser "larger than 1 MiB"
printf '{"apps": [], "x": "%s \377"}' "$S" | bad
malformed "browser list not UTF-8" browser "not UTF-8"
printf '\357\273\277{"apps": [], "x": "%s"}' "$S" | bad
malformed "browser list with a byte-order mark" browser "starts with a byte-order mark"
printf '{"apps": [%s]}' "$S" | bad
malformed "browser list not JSON" browser "not valid JSON (line 1, column 11: Expecting value)"
printf '{"apps": [], "%s": 1, "%s": 2}' "$S" "$S" | bad
malformed "browser list with a duplicate key" browser "a duplicate key in an object"
printf '{"apps": [], "%s": NaN}' "$S" | bad
malformed "browser list with NaN" browser "a non-finite number"
printf '["%s"]' "$S" | bad
malformed "browser list as an array" browser "the top level is not an object with an array apps"
printf '{"apps": {"%s": 1}}' "$S" | bad
malformed "browser list with apps not an array" browser "the top level is not an object with an array apps"
printf '{"apps": [{"info": "%s"}]}' "$S" | bad
malformed "browser entry without type" browser "entry 1 is not an object with a string type"
printf '{"apps": [{"type": "android", "x": "%s"}]}' "$S" | bad
malformed "android entry without info" browser "entry 1 has no object info"
browser_list "$chrome" "$(entry "org.$S" "release=$FB")" | bad
malformed "a bad package_name" browser "entry 2 has no valid package_name"
printf '{"apps": [{"type": "android", "info": {"package_name": "a.b", "signatures": "%s"}}]}' "$S" | bad
malformed "signatures not an array" browser "entry 1 has no array signatures"
browser_list "$(entry com.example.app "$S=$(fp a)")" | bad
malformed "a lower-case fingerprint" browser \
  "signature 1 of entry 1 has no fingerprint of 32 colon-separated upper-case hex bytes"
browser_list "$(entry com.example.app "$S=$(fp A | cut -c 4-)")" | bad
malformed "a 31-byte fingerprint" browser \
  "signature 1 of entry 1 has no fingerprint of 32 colon-separated upper-case hex bytes"
printf '{"apps": [{"type": "android", "x": "%s", "info": {"package_name": "a.b", "signatures": [{"cert_fingerprint_sha256": "%s"}, {"build": 5, "cert_fingerprint_sha256": "%s"}]}}]}' \
  "$S" "$FA1" "$FA1" | bad
malformed "a numeric build" browser "signature 2 of entry 1 has a build that is not a string"
printf '{"apps": [{"type": "web", "info": "%s"}]}' "$S" | bad
malformed "no android entry" browser "no entry of type android"

{ psl_list "$icann"$'\n'"$S.example" "$private"; printf '// %s ' "$S"; head -c 4194304 /dev/zero | tr '\0' ' '; } | bad
malformed "PSL over 4 MiB" psl "larger than 4 MiB"
{ psl_list "$icann"$'\n'"$S.example" "$private"; printf '\377\n'; } | bad
malformed "PSL not UTF-8" psl "not UTF-8"
{ psl_list "$icann"$'\n'"$S.example" "$private"; printf 'x\000\n'; } | bad
malformed "PSL with a NUL byte" psl "a NUL byte"
for marker in "BEGIN ICANN" "END ICANN" "BEGIN PRIVATE" "END PRIVATE"; do
  psl_list "$icann"$'\n'"$S.example" "$private" | grep -vxF "// ===$marker DOMAINS===" | bad
  malformed "PSL without $marker" psl "the line // ===$marker DOMAINS=== is missing"
done
{ psl_list "$icann"$'\n'"$S.example" "$private"; echo "// ===END PRIVATE DOMAINS==="; } | bad
malformed "PSL with a marker twice" psl "the line // ===END PRIVATE DOMAINS=== appears more than once"
printf '%s\n' "// ===BEGIN PRIVATE DOMAINS===" "$S.example" "// ===END PRIVATE DOMAINS===" \
  "// ===BEGIN ICANN DOMAINS===" "com" "// ===END ICANN DOMAINS===" | bad
malformed "PSL with markers out of order" psl "the section markers are out of order"
psl_list "// only a comment $S" "$private" | bad
malformed "PSL with an empty ICANN section" psl "the ICANN section has no rule"
psl_list "$icann" "// only a comment $S" | bad
malformed "PSL with an empty PRIVATE section" psl "the PRIVATE section has no rule"
printf '<!DOCTYPE html>\n<html><body>%s</body></html>\n' "$S" | bad
malformed "PSL as an HTML page" psl "the line // ===BEGIN ICANN DOMAINS=== is missing"

begin "valid sample files pass check"
for f in "$fx"/browser-*.json; do check "$f passes" python3 "$compare" check browser "$f"; done
for f in "$fx"/psl-*.dat; do check "$f passes" python3 "$compare" check psl "$f"; done
end

# --- Finding the update issue ---------------------------------------------------------------------------------------

marker='<!-- list-update/pinned-lists -->'
issue() { # NUMBER LOGIN BODY [EXTRA]
  printf '{"number": %s, "state": "open", "user": {"login": "%s"}, "body": "%s"%s}' "$1" "$2" "$3" "${4:-}"
}
bot='github-actions[bot]'
# find_issue NAME EXPECTED JSON: the expected output of find-issue.
find_issue() {
  begin "find-issue: $1"
  status=0
  printf '%s' "$3" | python3 "$compare" find-issue > "$log" 2>&1 || status=$?
  check "exit 0" eq "$status" 0
  check "the output" eq "$(cat "$log")" "$2"
  end
}
find_issue "no issue" "" '[[]]'
find_issue "a matching issue" 5 "[[$(issue 5 "$bot" "$marker\\nreport")]]"
find_issue "the bot's issue without the marker" "" "[[$(issue 5 "$bot" "report $marker")]]"
find_issue "the marker in another user's issue" "" "[[$(issue 5 someone "$marker")]]"
find_issue "a pull request with the marker" "" "[[$(issue 5 "$bot" "$marker" ', "pull_request": {}')]]"
find_issue "two matches" 4 "[[$(issue 9 "$bot" "$marker")], [$(issue 4 "$bot" "$marker\\r\\nx")]]"
find_issue "a flat array" 6 "[$(issue 6 "$bot" "$marker")]"
begin "find-issue: invalid JSON"
status=0
printf '[[{' | python3 "$compare" find-issue > "$log" 2>&1 || status=$?
check "exit 1" eq "$status" 1
end

# --- The update script ----------------------------------------------------------------------------------------------

browser_path=app/src/main/res/raw/privileged_apps.json
psl_path=app/src/main/res/raw/public_suffix_list.dat
origin="$top/origin.git"
seed="$top/seed"
clone="$top/clone"
git init -q --bare "$origin"
git -C "$origin" config uploadpack.allowFilter true
git -C "$origin" config uploadpack.allowAnySHA1InWant true
git init -q "$seed"
git -C "$seed" remote add origin "file://$origin"
mkdir -p "$seed/app/src/main/res/raw" "$seed/.github/workflows"
cp "$fx/browser-base.json" "$seed/$browser_path"
cp "$fx/psl-base.dat" "$seed/$psl_path"
echo 'name: build' > "$seed/.github/workflows/build.yml"
git -C "$seed" add -A
git -C "$seed" commit -q -m main
git -C "$seed" push -q origin HEAD:refs/heads/main
git -C "$seed" checkout -q -b other
echo other > "$seed/other.txt"
git -C "$seed" add -A
git -C "$seed" commit -q -m other
git -C "$seed" push -q origin HEAD:refs/heads/other
git -C "$seed" checkout -q main
git clone -q --no-checkout --filter=blob:none "file://$origin" "$clone"

rev() { git -C "$origin" rev-parse -q --verify "refs/heads/$1" || true; }
update_tip() { rev list-update/pinned-lists; }
only_known_refs() {
  [ -z "$(git -C "$origin" for-each-ref --format='%(refname)' \
    | grep -vxE 'refs/heads/(main|other|list-update/pinned-lists)' || true)" ]
}
# downloads BROWSER PSL: the stub's downloads; "-" for a failing download.
downloads() {
  rm -rf "$top/downloads"
  mkdir "$top/downloads"
  if [ "$1" != - ]; then cp "$1" "$top/downloads/apps.json"; fi
  if [ "$2" != - ]; then cp "$2" "$top/downloads/public_suffix_list.dat"; fi
}
# run_update NAME [VARIABLE=VALUE...]: runs the update script; sets status and summary.
run_update() {
  begin "$1"
  shift
  n=$((n + 1))
  summary="$top/summary-$n"
  : > "$summary"
  mkdir "$top/runner-$n"
  : > "$top/gh.log"
  : > "$top/curl.log"
  rm -f "$top/gh-body"
  local main_before other_before
  main_before="$(rev main)"
  other_before="$(rev other)"
  status=0
  env -u GH_TOKEN "$@" DOWNLOADS="$top/downloads" GITHUB_STEP_SUMMARY="$summary" RUNNER_TEMP="$top/runner-$n" \
    GITHUB_REPOSITORY=o/r GITHUB_RUN_ID=1 GITHUB_SERVER_URL=https://github.com REPO_DIR="$clone" \
    "$update" > "$log" 2>&1 || status=$?
  check "main kept its tip" eq "$(rev main)" "$main_before"
  check "other kept its tip" eq "$(rev other)" "$other_before"
  check "no other ref" only_known_refs
  check "nothing of a download in the log" lacks "$log" znew
}
one_commit_on_main() { # TIP
  [ "$(git -C "$origin" rev-list --parents -n 1 "$1" | cut -d' ' -f2-)" = "$(rev main)" ]
}
changed_paths() { git -C "$origin" diff --name-only "$(rev main)" "$1" | tr '\n' ' '; }
same_blob() { git -C "$origin" show "$1:$2" | cmp -s - "$3"; }
no_issue_write() { ! grep -qE -- '--method (POST|PATCH)' "$top/gh.log"; }
gh_unused() { [ ! -s "$top/gh.log" ]; }
hand_commit() { # MESSAGE COMMAND...: a commit by person on top of the update branch
  local message="$1"
  shift
  git -C "$seed" fetch -q origin refs/heads/list-update/pinned-lists
  git -C "$seed" checkout -q --detach FETCH_HEAD
  (cd "$seed" && "$@")
  git -C "$seed" commit -q -a -m "$message"
  git -C "$seed" push -q origin HEAD:refs/heads/list-update/pinned-lists
  git -C "$seed" checkout -q main
}
bot_ident='github-actions[bot] <41898282+github-actions[bot]@users.noreply.github.com>'

downloads "$fx/browser-base.json" "$fx/psl-base.dat"
run_update "downloads equal main"
check "exit 0" eq "$status" 0
check "no branch" eq "$(update_tip)" ""
check "no gh call" gh_unused
check "https only" has "$top/curl.log" "--proto =https --proto-redir =https"
check "the size limit of the browser list" has "$top/curl.log" "--max-filesize 1048576"
check "the size limit of the PSL" has "$top/curl.log" "--max-filesize 4194304"
check "the summary" has "$summary" "Both lists are current; nothing was pushed."
end

downloads "$fx/browser-base.json" "$fx/psl-added.dat"
run_update "a rule added, no branch, no issue"
t1="$(update_tip)"
check "exit 0" eq "$status" 0
check "the branch" eq "${t1:+set}" set
check "one commit on main" one_commit_on_main "$t1"
check "the author and committer" eq "$(git -C "$origin" log -1 --format='%an <%ae>|%cn <%ce>' "$t1")" "$bot_ident|$bot_ident"
check "only the PSL changed" eq "$(changed_paths "$t1")" "$psl_path "
check "the PSL verbatim" same_blob "$t1" "$psl_path" "$fx/psl-added.dat"
check "the subject" eq "$(git -C "$origin" log -1 --format=%s "$t1")" "IMPORTANT: Update the Public Suffix List"
check "one POST with the subject" eq "$(grep -cF -- '--method POST repos/o/r/issues -f title=IMPORTANT: Update the Public Suffix List -F body=@' "$top/gh.log")" 1
check "no PATCH" lacks "$top/gh.log" "PATCH"
check "the marker" has "$top/gh-body" "<!-- list-update/pinned-lists -->"
check "the compare link" has "$top/gh-body" "(https://github.com/o/r/compare/main...list-update/pinned-lists?expand=1)"
check "the entries" has "$top/gh-body" "- znew1.example"
check "the issue in the summary" has "$summary" "https://github.com/o/r/issues/42"
check "the link in the summary" has "$summary" "compare/main...list-update/pinned-lists?expand=1"
end

run_update "the same downloads again"
check "exit 0" eq "$status" 0
check "the tip unchanged" eq "$(update_tip)" "$t1"
check "no POST or PATCH" no_issue_write
check "the summary" has "$summary" "list-update/pinned-lists already holds this update."
end

issue 7 "$bot" "$marker\\nold" | sed 's/^/[[/; s/$/]]/' > "$top/issues-7.json"
downloads "$fx/browser-added.json" "$fx/psl-added.dat"
run_update "another change, branch exists, issue 7 open" GH_ISSUES="$top/issues-7.json"
t2="$(update_tip)"
check "exit 0" eq "$status" 0
check "a new tip" eq "$([ "$t2" != "$t1" ] && echo new)" new
check "one commit on main" one_commit_on_main "$t2"
check "both lists changed" eq "$(changed_paths "$t2")" "$browser_path $psl_path "
check "PATCH of issue 7 with the new title" has "$top/gh.log" \
  "--method PATCH repos/o/r/issues/7 -f title=IMPORTANT: Update the privileged-browser list and the Public Suffix List"
check "no POST" lacks "$top/gh.log" "POST"
check "the recreation" has "$top/gh-body" "The branch was deleted and pushed anew with this update."
check "Closes #7" has "$top/gh-body" "Closes #7"
end

issue 7 "$bot" "old" | sed 's/^/[[/; s/$/]]/' > "$top/issues-7-no-marker.json"
downloads "$fx/browser-added.json" "$fx/psl-added2.dat"
run_update "another change, issue 7 without the marker" GH_ISSUES="$top/issues-7-no-marker.json"
check "exit 0" eq "$status" 0
check "a POST" has "$top/gh.log" "--method POST repos/o/r/issues"
check "no PATCH" lacks "$top/gh.log" "PATCH"
end

git -C "$origin" update-ref -d refs/heads/list-update/pinned-lists
downloads - "$fx/psl-added.dat"
run_update "browser download fails, PSL changed, no branch"
t3="$(update_tip)"
check "exit 1" eq "$status" 1
check "the error names the list" has "$log" "::error::The privileged-browser list could not be downloaded: curl: (22) The requested URL returned error: 404."
check "only the PSL changed" eq "$(changed_paths "$t3")" "$psl_path "
check "the issue names the failed list" has "$top/gh-body" "**The privileged-browser list could not be checked in this run**"
check "the summary names the failure" has "$summary" "- privileged-browser list: failed: The privileged-browser list could not be downloaded"
end

printf '{"apps": [' > "$top/browser-bad.json"
downloads "$top/browser-bad.json" "$fx/psl-added2.dat"
run_update "browser list malformed, PSL changed, branch exists"
check "exit 1" eq "$status" 1
check "the error" has "$log" "::error::The downloaded privileged-browser list is malformed: not valid JSON"
check "the tip unchanged" eq "$(update_tip)" "$t3"
check "no POST or PATCH" no_issue_write
end

downloads "$fx/browser-base.json" "$fx/psl-base.dat"
run_update "downloads equal main, branch exists"
check "exit 0" eq "$status" 0
check "the tip unchanged" eq "$(update_tip)" "$t3"
check "the warning" has "$log" "::warning::list-update/pinned-lists exists although main holds the current lists; delete the branch and close its issue."
check "no gh call" gh_unused
end

downloads - "$fx/psl-base.dat"
run_update "browser download fails, PSL equal, branch exists"
check "exit 1" eq "$status" 1
check "the error names the list" has "$log" "::error::The privileged-browser list could not be downloaded"
check "no warning" lacks "$log" "::warning::"
check "the tip unchanged" eq "$(update_tip)" "$t3"
check "no gh call" gh_unused
end

git -C "$origin" update-ref -d refs/heads/list-update/pinned-lists
downloads "$fx/browser-base.json" "$fx/psl-added.dat"
run_update "gh fails after the push" GH_STUB_FAIL=1
t4="$(update_tip)"
check "exit 1" eq "$status" 1
check "the branch pushed" eq "${t4:+set}" set
check "the error" has "$log" "::error::The open issues could not be listed: HTTP 403"
check "the link in the summary" has "$summary" "(https://github.com/o/r/compare/main...list-update/pinned-lists?expand=1)"
end

hand_commit "by hand" sh -c 'echo notes > README.md && git add README.md'
t5="$(update_tip)"
downloads "$fx/browser-base.json" "$fx/psl-added2.dat"
run_update "a commit by hand on the branch, download changed"
t6="$(update_tip)"
check "exit 0" eq "$status" 0
check "one commit on main" one_commit_on_main "$t6"
check "without the commit by hand" eq "$(git -C "$origin" merge-base --is-ancestor "$t5" "$t6" && echo kept || echo dropped)" dropped
check "only the PSL changed" eq "$(changed_paths "$t6")" "$psl_path "
end

hand_commit "drop the PSL" git rm -q "$psl_path"
t7="$(update_tip)"
run_update "a commit by hand deletes the PSL, same downloads"
t8="$(update_tip)"
check "exit 0" eq "$status" 0
check "a new tip" eq "$([ "$t8" != "$t7" ] && echo new)" new
check "one commit on main" one_commit_on_main "$t8"
check "the browser list at the tip" git -C "$origin" cat-file -e "$t8:$browser_path"
check "the PSL at the tip" same_blob "$t8" "$psl_path" "$fx/psl-added2.dat"
end

printf '{"apps": []}\n' > "$seed/$browser_path"
git -C "$seed" commit -q -a -m "a malformed pinned copy"
git -C "$seed" push -q origin HEAD:refs/heads/main
downloads "$fx/browser-base.json" "$fx/psl-base.dat"
run_update "the pinned copy on main malformed"
check "exit 1" eq "$status" 1
check "the error names the pinned copy" has "$log" "::error::The pinned copy of the privileged-browser list on main is malformed: no entry of type android."
end

begin "the outer job summary unchanged"
if [ -n "$outer_summary" ]; then
  check "the same size and cksum" eq "$( [ -f "$outer_summary" ] && cksum < "$outer_summary" || true)" "$outer_cksum"
fi
end

if [ "$failures" -gt 0 ]; then
  echo "$failures case(s) failed."
  exit 1
fi
echo "All tests of update-pinned-lists.sh and compare-pinned-lists.py passed."
