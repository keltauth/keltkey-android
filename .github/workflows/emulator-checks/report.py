#!/usr/bin/env python3
"""The combined report of emulator-checks.yml (emulator-checks R4.2, M15, T2; emulator-checks-split M9, T5), for the
job report.

Usage: python3 .github/workflows/emulator-checks/report.py ‹folder›, where ‹folder› holds the result-‹job›-api‹n›
artifacts, each with the report.json of one job (steps.py writes it); ‹job› is a group and its part, as in G5c, or a
whole group, as in G1.

Inputs (environment): MATRIX (the plan's matrix, JSON; empty when plan did not succeed), PLAN_RESULT (the result of
the job plan), BUILD_RUN, BUILD_BRANCH, BUILD_SHA, GITHUB_SERVER_URL, GITHUB_REPOSITORY, GITHUB_STEP_SUMMARY.

It writes the summary to GITHUB_STEP_SUMMARY and to emulator-report/report.md, and the combined data to
emulator-report/report.json: the build-apk run with its branch and commit, one line per job (a part of a split group
is a job of its own, "G5c API 34") with its status and counts per result, every step that is not passed with its checks and reason, and the feasibility points. A job
without a report shows as not reported, a job whose report still says running as not finished, and a job whose
setup ran without the webauthn.io passkey (design M27) says so in its status. It exits 0 once the
report is written. Python 3.8+ standard library only.
"""

import json
import os
import re
import sys
from pathlib import Path

# The step results of the requirements' glossary, in the report's column order (T5).
RESULTS = ("passed", "known behaviour", "failed", "blocked", "not feasible", "site unavailable", "not on this API")
NO_REPORT = "no report: failed, cancelled or not started"
NOT_FINISHED = "did not finish (failed or cancelled)"
RUN_NUMBER = re.compile(r"[0-9]+")
SHA = re.compile(r"[0-9a-f]{40}")


def load(folder):
    """{(job, api): report} of every report.json below folder, job being group and part ("G5c", "G1"); a file that
    cannot be read is skipped."""
    reports = {}
    for path in sorted(Path(folder).glob("**/report.json")):
        try:
            report = json.loads(path.read_text(encoding="utf-8"))
            reports[(str(report["group"]) + str(report.get("part") or ""), int(report["api"]))] = report
        except (OSError, ValueError, KeyError, TypeError):
            print(f"::warning::{path} is not a job report; skipped.")
    return reports


def cell(text):
    """Text from a job's report, safe inside a Markdown table cell or list item."""
    return re.sub(r"\s+", " ", str(text)).replace("|", "\\|").strip()


def counts(report):
    out = {result: 0 for result in RESULTS}
    for step in report.get("steps", []):
        if step.get("result") in out:
            out[step["result"]] += 1
    return out


def status(report):
    if report is None:
        return NO_REPORT
    if report.get("status") == "setup failed":
        return f"setup failed: {cell((report.get('setup') or {}).get('reason', ''))}"
    if report.get("status") == "finished":
        without = (report.get("setup") or {}).get("without")
        return f"finished; {cell(without)}" if without else "finished"
    return NOT_FINISHED


def summarise(matrix, reports, plan_result, build):
    """(Markdown, data) of the combined report. build: id, branch, sha, url (any may be empty)."""
    data = {"build_run": build, "plan": plan_result, "jobs": [], "not_passed": []}
    if build.get("url"):
        run = f"[{build['id']}]({build['url']})"
    else:
        run = cell(build.get("id")) or "not given"
    lines = ["## emulator-checks report", ""]
    if build.get("branch") or build.get("sha"):
        lines.append(f"build-apk run {run}, branch `{cell(build.get('branch'))}`, commit `{build.get('sha', '')[:7]}`.")
    else:
        lines.append(f"build-apk run {run}.")
    lines.append("")
    if plan_result != "success":
        lines.append(f"No emulator job ran: the job plan did not succeed ({cell(plan_result) or 'unknown'}), so it "
                     f"refused the start. Its log names the reason.")
        return "\n".join(lines) + "\n", data
    if not matrix:
        lines.append("No job matched the ticked groups and API levels: G3 and G9 run on API 37 only.")
        return "\n".join(lines) + "\n", data
    lines += ["| Job | Status | " + " | ".join(RESULTS) + " |", "|---|---|" + "---:|" * len(RESULTS)]
    feasibility = []
    for job in matrix:
        group, part, api = job["group"], job.get("part") or "", int(job["api"])
        name = group + part
        report = reports.get((name, api))
        n = counts(report or {})
        data["jobs"].append({"job": name, "group": group, "part": part, "api": api, "status": status(report),
                             "counts": n})
        lines.append(f"| {name} API {api} | {status(report)} | " + " | ".join(str(n[r]) for r in RESULTS) + " |")
        for step in (report or {}).get("steps", []):
            if step.get("result") == "passed":
                continue
            entry = {"job": name, "group": group, "part": part, "api": api, "step": step.get("step"),
                     "checks": step.get("checks", []), "result": step.get("result"), "reason": step.get("reason", "")}
            data["not_passed"].append(entry)
        for point, value in sorted(((report or {}).get("feasibility") or {}).items()):
            holds = "holds" if value.get("holds") else "fails"
            feasibility.append(f"- {name} API {api}: {cell(point)} {holds}: {cell(value.get('evidence', ''))}")
    lines += ["", "### Steps that did not pass", ""]
    if data["not_passed"]:
        for e in data["not_passed"]:
            checks = ", ".join(str(c) for c in e["checks"]) or "no check"
            lines.append(f"- {e['job']} API {e['api']} step {cell(e['step'])} ({cell(checks)}): {cell(e['result'])}: "
                         f"{cell(e['reason'])}")
    else:
        lines.append("None.")
    if feasibility:
        lines += ["", "### Feasibility points", ""] + feasibility
    return "\n".join(lines) + "\n", data


def build_of(env):
    """The build-apk run from the plan's outputs; the link only for a run number."""
    number = env.get("BUILD_RUN", "")
    sha = env.get("BUILD_SHA", "")
    build = {"id": number, "branch": env.get("BUILD_BRANCH", ""), "sha": sha if SHA.fullmatch(sha) else "", "url": ""}
    if RUN_NUMBER.fullmatch(number):
        build["url"] = (f"{env.get('GITHUB_SERVER_URL', 'https://github.com')}/{env.get('GITHUB_REPOSITORY', '')}"
                        f"/actions/runs/{number}")
    return build


def main(argv, env):
    folder = argv[1] if len(argv) > 1 else "results"
    try:
        matrix = json.loads(env.get("MATRIX") or '{"include": []}').get("include", [])
    except ValueError:
        matrix = []
    text, data = summarise(matrix, load(folder), env.get("PLAN_RESULT", ""), build_of(env))
    out = Path("emulator-report")
    out.mkdir(exist_ok=True)
    (out / "report.md").write_text(text, encoding="utf-8")
    (out / "report.json").write_text(json.dumps(data, indent=1, ensure_ascii=False) + "\n", encoding="utf-8")
    if env.get("GITHUB_STEP_SUMMARY"):
        with open(env["GITHUB_STEP_SUMMARY"], "a", encoding="utf-8") as file:
            file.write(text)
    print(text)
    return 0


if __name__ == "__main__":
    sys.exit(main(sys.argv, os.environ))
