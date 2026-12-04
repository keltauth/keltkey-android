#!/usr/bin/env python3
"""Validation, classification and texts of the job update pinned lists (pinned-list-updates M4, M7, T5-T7, T9,
design §5 and §7).

  check browser|psl FILE
  compare OUT --run-url URL [--browser OLD NEW] [--psl OLD NEW]
  find-issue < the JSON of gh api --paginate --slurp

It never prints the content of a list: error reasons name only positions, entry numbers and fixed texts. Downloaded
entries go only to OUT/message and OUT/report.md. Exit status: 0 success, 1 malformed input, 2 usage.
Python 3.8 or later, standard library only.
"""

import argparse
import json
import math
import re
import sys
from pathlib import Path

BROWSER_LIMIT = 1048576
PSL_LIMIT = 4194304
REPORT_LIMIT = 60000
# Room kept for the fixed texts that may follow once the entries are cut (§5.4).
REPORT_RESERVE = 2000

BROWSER_PATH = "app/src/main/res/raw/privileged_apps.json"
PSL_PATH = "app/src/main/res/raw/public_suffix_list.dat"
BRANCH = "list-update/pinned-lists"
ISSUE_MARKER = "<!-- list-update/pinned-lists -->"
BOT_LOGIN = "github-actions[bot]"

MARKERS = (
    "// ===BEGIN ICANN DOMAINS===",
    "// ===END ICANN DOMAINS===",
    "// ===BEGIN PRIVATE DOMAINS===",
    "// ===END PRIVATE DOMAINS===",
)
PACKAGE_RE = re.compile(r"[A-Za-z][A-Za-z0-9_]*(\.[A-Za-z][A-Za-z0-9_]*)+")
FINGERPRINT_RE = re.compile(r"[0-9A-F]{2}(:[0-9A-F]{2}){31}")
# The line breaks of Kotlin's lineSequence(), which the app's PublicSuffixList.parseRules reads.
LINE_RE = re.compile(r"\r\n|\n|\r")
BACKTICKS_RE = re.compile(r"`+")

CLASSES = ("none", "normal", "important", "critical")
CRITICAL_LINE = (
    "**CRITICAL**: a browser package loses a certificate fingerprint, or keeps it for userdebug builds only; "
    "KeltKey on production phones refuses the builds signed with it once the app ships this list."
)
IMPORTANT_LINE = (
    "**IMPORTANT**: new public suffixes; once the app ships this list, KeltKey refuses them as rpId, "
    "except for a website on exactly that host."
)
NO_PAIR = "No pair changed; only other parts of the file changed."
NO_RULE = "No rule changed; only other parts of the file changed."
PAIR_TITLE = "(package name, SHA-256 certificate fingerprint)"
USERDEBUG_TITLE = "Now userdebug only (refused on production phones):"


class Malformed(Exception):
    pass


# --- The browser list (§5.1) ---------------------------------------------------------------------------------------

def _pairs_hook(pairs):
    seen = set()
    for key, _ in pairs:
        if key in seen:
            raise Malformed("a duplicate key in an object")
        seen.add(key)
    return dict(pairs)


def _constant(_):
    raise Malformed("a non-finite number")


def _float(text):
    value = float(text)
    if not math.isfinite(value):
        raise Malformed("a non-finite number")
    return value


def read_browser(data):
    """Returns the signatures of the android entries as (package name, fingerprint, build or None)."""
    if len(data) > BROWSER_LIMIT:
        raise Malformed("larger than 1 MiB")
    if data.startswith(b"\xef\xbb\xbf"):
        raise Malformed("starts with a byte-order mark")
    try:
        text = data.decode("utf-8")
    except UnicodeDecodeError:
        raise Malformed("not UTF-8") from None
    try:
        root = json.loads(text, object_pairs_hook=_pairs_hook, parse_constant=_constant, parse_float=_float)
    except json.JSONDecodeError as error:
        raise Malformed("not valid JSON (line %d, column %d: %s)" % (error.lineno, error.colno, error.msg)) from None
    except (ValueError, RecursionError):
        raise Malformed("not valid JSON") from None
    if not isinstance(root, dict) or not isinstance(root.get("apps"), list):
        raise Malformed("the top level is not an object with an array apps")
    signatures = []
    android = 0
    for n, entry in enumerate(root["apps"], 1):
        if not isinstance(entry, dict) or not isinstance(entry.get("type"), str):
            raise Malformed("entry %d is not an object with a string type" % n)
        if entry["type"] != "android":
            continue
        android += 1
        info = entry.get("info")
        if not isinstance(info, dict):
            raise Malformed("entry %d has no object info" % n)
        package = info.get("package_name")
        if not isinstance(package, str) or not PACKAGE_RE.fullmatch(package):
            raise Malformed("entry %d has no valid package_name" % n)
        if not isinstance(info.get("signatures"), list):
            raise Malformed("entry %d has no array signatures" % n)
        for m, signature in enumerate(info["signatures"], 1):
            fingerprint = signature.get("cert_fingerprint_sha256") if isinstance(signature, dict) else None
            if not isinstance(fingerprint, str) or not FINGERPRINT_RE.fullmatch(fingerprint):
                raise Malformed(
                    "signature %d of entry %d has no fingerprint of 32 colon-separated upper-case hex bytes" % (m, n))
            build = signature.get("build")
            if build is not None and not isinstance(build, str):
                raise Malformed("signature %d of entry %d has a build that is not a string" % (m, n))
            signatures.append((package, fingerprint, build))
    if android == 0:
        raise Malformed("no entry of type android")
    return signatures


# --- The Public Suffix List (§5.2) ---------------------------------------------------------------------------------

def rule_of(line):
    """A line as PublicSuffixList.parseRules reads it, without its IDN conversion; None for no rule."""
    rule = line.strip().split(" ", 1)[0].split("\t", 1)[0]
    if not rule or rule.startswith("//"):
        return None
    return rule


def read_psl(data):
    """Returns the set of rules of the whole file."""
    if len(data) > PSL_LIMIT:
        raise Malformed("larger than 4 MiB")
    try:
        text = data.decode("utf-8")
    except UnicodeDecodeError:
        raise Malformed("not UTF-8") from None
    if "\0" in text:
        raise Malformed("a NUL byte")
    lines = LINE_RE.split(text)
    found = {marker: [i for i, line in enumerate(lines) if line == marker] for marker in MARKERS}
    for marker in MARKERS:
        if not found[marker]:
            raise Malformed("the line %s is missing" % marker)
    for marker in MARKERS:
        if len(found[marker]) > 1:
            raise Malformed("the line %s appears more than once" % marker)
    at = [found[marker][0] for marker in MARKERS]
    if at != sorted(at):
        raise Malformed("the section markers are out of order")
    if not any(rule_of(line) for line in lines[at[0] + 1:at[1]]):
        raise Malformed("the ICANN section has no rule")
    if not any(rule_of(line) for line in lines[at[2] + 1:at[3]]):
        raise Malformed("the PRIVATE section has no rule")
    return {rule for rule in map(rule_of, lines) if rule}


READERS = {"browser": read_browser, "psl": read_psl}


def load(kind, path):
    try:
        data = Path(path).read_bytes()
    except OSError as error:
        raise Malformed("cannot be read (%s)" % error.strerror) from None
    return data, READERS[kind](data)


# --- Comparison (§5.3) ---------------------------------------------------------------------------------------------

def compare_browser(old, new):
    old_pairs = {(p, f) for p, f, _ in old}
    new_pairs = {(p, f) for p, f, _ in new}
    old_prod = {(p, f) for p, f, b in old if b != "userdebug"}
    new_prod = {(p, f) for p, f, b in new if b != "userdebug"}

    def lines(pairs):
        return sorted("%s %s" % pair for pair in pairs)

    removed = lines(old_pairs - new_pairs)
    userdebug_only = lines((old_prod - new_prod) & new_pairs)
    added = lines(new_pairs - old_pairs)
    critical = bool(removed or userdebug_only)
    groups = [
        ("Removed %s:" % PAIR_TITLE, removed),
        (USERDEBUG_TITLE, userdebug_only),
        ("Added %s:" % PAIR_TITLE, added),
    ]
    return ("critical" if critical else "normal"), CRITICAL_LINE if critical else None, groups, NO_PAIR


def compare_psl(old, new):
    added = sorted(new - old)
    removed = sorted(old - new)
    important = bool(added)
    groups = [("Added rules:", added), ("Removed rules:", removed)]
    return ("important" if important else "normal"), IMPORTANT_LINE if important else None, groups, NO_RULE


LISTS = (
    # key, label for headings, label for the commit message, comparison
    ("browser", "Privileged-browser list", "Privileged-browser list (%s):" % BROWSER_PATH, compare_browser),
    ("psl", "Public Suffix List", "Public Suffix List (%s):" % PSL_PATH, compare_psl),
)
SUBJECT_NAMES = {"browser": "the privileged-browser list", "psl": "the Public Suffix List"}


# --- The report (§5.4, §7.2) ---------------------------------------------------------------------------------------

def longest_backticks(line):
    return max((len(run) for run in BACKTICKS_RE.findall(line)), default=0)


class Report:
    """report.md, at most REPORT_LIMIT characters; entries stand in fenced blocks."""

    def __init__(self):
        self.parts = []
        self.size = 0
        self.cut = False

    def add(self, text):
        self.parts.append(text)
        self.size += len(text)

    @staticmethod
    def block(lines):
        fence = "`" * max(3, 1 + max((longest_backticks(line) for line in lines), default=0))
        return "%stext\n%s\n%s\n" % (fence, "\n".join(lines), fence)

    def entries(self, title, lines):
        self.add("%s\n\n" % title)
        kept = []
        if not self.cut:
            budget = REPORT_LIMIT - REPORT_RESERVE - self.size
            size = 0
            longest = 0
            for line in lines:
                longest = max(longest, longest_backticks(line))
                fence = max(3, longest + 1)
                if size + len(line) + 1 + 2 * fence + len("text\n\n") > budget:
                    self.cut = True
                    break
                kept.append(line)
                size += len(line) + 1
        if kept:
            self.add(self.block(kept))
        if len(kept) < len(lines):
            self.add("%s… and %d more\n" % ("\n" if kept else "", len(lines) - len(kept)))
        self.add("\n")

    def text(self):
        if self.cut:
            self.add("*The report is cut here; the commit message on `%s` lists every entry.*\n" % BRANCH)
        text = "".join(self.parts).rstrip("\n") + "\n"
        assert len(text) <= REPORT_LIMIT
        return text


def run_compare(args):
    given = [(key, getattr(args, key)) for key, _, _, _ in LISTS if getattr(args, key)]
    if not given:
        print("compare needs --browser or --psl.", file=sys.stderr)
        return 2
    loaded = {}
    for key, (old, new) in given:
        for path in (old, new):
            try:
                loaded[path] = load(key, path)
            except Malformed as error:
                print("%s: %s" % (path, error), file=sys.stderr)
                return 1

    out = Path(args.out)
    out.mkdir(parents=True, exist_ok=True)
    level = 0
    changed = []
    message = []
    report = Report()
    for key, heading, title, compare in LISTS:
        paths = getattr(args, key)
        if not paths:
            continue
        (old_data, old), (new_data, new) = loaded[paths[0]], loaded[paths[1]]
        report.add("### %s\n\n" % heading)
        if old_data == new_data:
            report.add("Unchanged.\n\n")
            continue
        changed.append(key)
        cls, class_line, groups, nothing = compare(old, new)
        level = max(level, CLASSES.index(cls))
        if class_line:
            report.add("%s\n\n" % class_line)
        message.append(title)
        if not any(lines for _, lines in groups):
            message.append(nothing)
            report.add("%s\n\n" % nothing)
        for group_title, lines in groups:
            if lines:
                message.append(group_title)
                message.extend("- %s" % line for line in lines)
                report.entries(group_title, ["- %s" % line for line in lines])
        message.append("")

    cls = CLASSES[level]
    if cls == "none":
        texts = ("", "")
    else:
        prefix = {"critical": "CRITICAL: ", "important": "IMPORTANT: "}.get(cls, "")
        subject = prefix + "Update " + " and ".join(SUBJECT_NAMES[key] for key in changed)
        body = "\n".join(message)
        texts = ("%s\n\n%s\nWorkflow-Run: %s\n" % (subject, body, args.run_url), report.text())
    (out / "class").write_text(cls + "\n", encoding="utf-8")
    (out / "message").write_text(texts[0], encoding="utf-8")
    (out / "report.md").write_text(texts[1], encoding="utf-8")
    return 0


# --- The update issue (§5.5) ---------------------------------------------------------------------------------------

def is_update_issue(item):
    if not isinstance(item, dict) or "pull_request" in item or item.get("state") != "open":
        return False
    user = item.get("user")
    body = item.get("body")
    number = item.get("number")
    if not isinstance(user, dict) or user.get("login") != BOT_LOGIN or not isinstance(body, str):
        return False
    if not isinstance(number, int) or isinstance(number, bool):
        return False
    return ISSUE_MARKER in LINE_RE.split(body)


def run_find_issue(_):
    try:
        root = json.loads(sys.stdin.buffer.read().decode("utf-8"))
    except (UnicodeDecodeError, ValueError, RecursionError):
        print("The list of issues is not valid JSON.", file=sys.stderr)
        return 1
    if not isinstance(root, list):
        print("The list of issues is not a JSON array.", file=sys.stderr)
        return 1
    items = []
    for element in root:
        items.extend(element if isinstance(element, list) else [element])
    numbers = [item["number"] for item in items if is_update_issue(item)]
    if numbers:
        print(min(numbers))
    return 0


def run_check(args):
    try:
        load(args.kind, args.file)
    except Malformed as error:
        print(error, file=sys.stderr)
        return 1
    return 0


def main():
    parser = argparse.ArgumentParser(prog="compare-pinned-lists.py")
    commands = parser.add_subparsers(dest="command")
    commands.required = True
    check = commands.add_parser("check")
    check.add_argument("kind", choices=("browser", "psl"))
    check.add_argument("file")
    check.set_defaults(run=run_check)
    compare = commands.add_parser("compare")
    compare.add_argument("out")
    compare.add_argument("--run-url", required=True)
    compare.add_argument("--browser", nargs=2, metavar=("OLD", "NEW"))
    compare.add_argument("--psl", nargs=2, metavar=("OLD", "NEW"))
    compare.set_defaults(run=run_compare)
    find_issue = commands.add_parser("find-issue")
    find_issue.set_defaults(run=run_find_issue)
    args = parser.parse_args()
    return args.run(args)


if __name__ == "__main__":
    sys.exit(main())
