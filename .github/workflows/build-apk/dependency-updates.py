#!/usr/bin/env python3
"""The newer dependency versions of lint's report, for the step "List newer dependency versions" of the job build in
build-apk.yml (build-warnings M14-M16, T6). Citations are build-warnings'.

Usage: python3 .github/workflows/build-apk/dependency-updates.py <sarif>, run from the repository root; <sarif> is
app/build/reports/lint-results-dev.sarif.

Input: the lint report in SARIF form, a JSON object with runs[].results[], at most 16 MiB. Only the results of the rules
GradleDependency and NewerVersionAvailable count; their message reads "A newer version of <package> than <in use> is
available: <available>" (a message of another form gives a row with the message as the package and "?" for both
versions). A result's location counts only when its uri is a relative path without a scheme and without "..", and its
startLine is a positive integer.

Environment: GITHUB_STEP_SUMMARY (required; the file the summary is appended to).

Output: with findings, the summary gets "### Newer dependency versions" and a table with one row per finding in report
order, then "Dependabot proposes these updates."; without findings one line says so. Standard output gets one
::notice:: line per finding, at its location when it has one (GitHub shows at most ten per step; the table lists all).
A report that is missing or cannot be read gives a summary line, and the second case also a ::warning:: line.

Exit codes: 0 in every case that concerns the report; 2 for a missing argument or a missing GITHUB_STEP_SUMMARY (a bug in
the workflow). Python 3.8+ standard library only.
"""

import json
import os
import re
import sys

RULES = ("GradleDependency", "NewerVersionAvailable")
MAX_BYTES = 16 * 1024 * 1024
MESSAGE = re.compile(r"A newer version of (\S+) than (\S+) is available: (\S+)")
SCHEME = re.compile(r"[A-Za-z][A-Za-z0-9+.\-]*:")
NO_REPORT = "Newer dependency versions: no lint report was written.\n"
UNREADABLE = "Newer dependency versions: the lint report cannot be read.\n"
NONE = "Newer dependency versions: none reported by lint.\n"


class ReportError(Exception):
    """A lint report that cannot be read, with the reason for the warning."""


def read_report(path):
    """The parsed report, or a ReportError."""
    try:
        if os.path.getsize(path) > MAX_BYTES:
            raise ReportError("it is larger than 16 MiB")
        with open(path, "r", encoding="utf-8") as f:
            report = json.load(f)
    except ReportError:
        raise
    except (OSError, UnicodeDecodeError, ValueError) as e:
        raise ReportError(str(e) or type(e).__name__)
    runs = report.get("runs") if isinstance(report, dict) else None
    if not isinstance(runs, list):
        raise ReportError("it is not a SARIF object with runs")
    for run in runs:
        results = run.get("results", []) if isinstance(run, dict) else None
        if not isinstance(results, list) or not all(isinstance(r, dict) for r in results):
            raise ReportError("a run has no list of results")
    return report


def location(result):
    """(file, line) of a result, or (None, None) when it has no usable location."""
    try:
        physical = result["locations"][0]["physicalLocation"]
        uri = physical["artifactLocation"]["uri"]
        line = physical["region"]["startLine"]
    except (KeyError, IndexError, TypeError):
        return None, None
    if not isinstance(uri, str) or not uri or isinstance(line, bool) or not isinstance(line, int) or line < 1:
        return None, None
    if SCHEME.match(uri) or uri.startswith(("/", "\\")) or ".." in re.split(r"[/\\]", uri):
        return None, None
    return uri, line


def findings(report):
    """A list of (package, in use, available, file, line), in report order."""
    found = []
    for run in report["runs"]:
        for result in run.get("results", []):
            if result.get("ruleId") not in RULES:
                continue
            message = result.get("message")
            text = message.get("text") if isinstance(message, dict) else None
            text = text if isinstance(text, str) else ""
            match = MESSAGE.fullmatch(text)
            versions = match.groups() if match else (text, "?", "?")
            found.append(versions + location(result))
    return found


def cell(text):
    """A table cell: no backtick, and a pipe escaped."""
    return text.replace("`", "").replace("|", "\\|")


def escape_data(text):
    return text.replace("%", "%25").replace("\r", "%0D").replace("\n", "%0A")


def escape_property(text):
    return escape_data(text).replace(":", "%3A").replace(",", "%2C")


def summary_text(found):
    if not found:
        return NONE
    lines = ["### Newer dependency versions", "", "| Package | In use | Available |", "|---|---|---|"]
    for package, in_use, available, _, _ in found:
        lines.append(f"| `{cell(package)}` | {cell(in_use)} | {cell(available)} |")
    lines += ["", "Dependabot proposes these updates.", ""]
    return "\n".join(lines)


def notice(package, in_use, available, file, line):
    where = f"file={escape_property(file)},line={line}," if file else ""
    return f"::notice {where}title=Newer version::{escape_data(f'{package} {in_use} → {available}')}"


def main(argv, environ, out):
    if len(argv) != 2:
        print("Usage: dependency-updates.py <lint-results.sarif>", file=sys.stderr)
        return 2
    summary = environ.get("GITHUB_STEP_SUMMARY")
    if not summary:
        print("::error::GITHUB_STEP_SUMMARY is not set.", file=sys.stderr)
        return 2
    path = argv[1]
    if not os.path.exists(path):
        text = NO_REPORT
    else:
        try:
            found = findings(read_report(path))
        except ReportError as e:
            print(f"::warning::The lint report {escape_data(path)} cannot be read: {escape_data(str(e))}", file=out)
            text = UNREADABLE
        else:
            text = summary_text(found)
            for item in found:
                print(notice(*item), file=out)
    with open(summary, "a", encoding="utf-8") as f:
        f.write(text)
    return 0


if __name__ == "__main__":
    sys.exit(main(sys.argv, os.environ, sys.stdout))
