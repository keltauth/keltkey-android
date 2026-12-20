#!/usr/bin/env python3
"""The job plan of emulator-checks.yml (emulator-checks R1, R2.1, T2; emulator-checks-split T2, T3;
emulator-checks-run-number M1-M3, T1): the start form's inputs and the build-apk run they name become the matrix of the
job run, or a refusal with its reason.

Usage: python3 .github/workflows/emulator-checks/plan.py (no arguments), in the job plan.

Inputs (environment): BUILD_RUN, API_34, API_37, G1 ... G9 (the start form; booleans as "true" or "false"),
REPOSITORY (owner/name), GH_TOKEN (the job's token, actions: read), GITHUB_REF_NAME (the suite's branch), GITHUB_SHA
(the suite's commit), GITHUB_API_URL, GITHUB_SERVER_URL, GITHUB_OUTPUT, GITHUB_STEP_SUMMARY.

BUILD_RUN is a build-apk run number, 164 or #164 (emulator-checks-run-number M1), or empty: then the newest suitable
run on the suite's branch (M2). Suitable is a successful manual (workflow_dispatch) build-apk run with the artifacts of
D, N, R and I (emulator-checks T3) and the test apps' artifact keltkey-test-apps (emulator-checks-split M1), none
expired; build-apk's runs are listed newest first (T1). It refuses (R1.3) when BUILD_RUN is neither, when no group or no
API level is ticked, when the number names no successful manual build-apk run of this repository or one that lacks an
artifact, and when the suite's branch has no suitable run. The summary names the run's number, branch and commit.
build_differs lists the build files of M3 whose contents differ between the run's commit and the suite's commit
("unknown" when a commit cannot be read), for the report's warning.

A ticked group runs all its parts (emulator-checks-split M5, M7, T2): the matrix holds one job per part of PARTS
and API level, listed by expected minutes, shortest first (M8, T3). On success it appends matrix= (JSON
{"include": [{"group": "G1", "part": "", "api": 34, "steps": "all"}, ...]}), count=, build_id=, build_number=,
build_branch=, build_sha= and build_differs= to GITHUB_OUTPUT and the job list to GITHUB_STEP_SUMMARY, and exits 0.
Ticked boxes that give no job (G3 or G9 with API 34 only) are not a refusal: count is 0 and the summary says so. run.py
reads a part's steps with steps_of(). On a refusal it prints one ::error:: line, writes nothing to GITHUB_OUTPUT and
exits 1. Python 3.8+ standard library only.
"""

import json
import os
import re
import sys
import traceback
import urllib.error
import urllib.parse
import urllib.request

# The groups of design §3 with their start-form descriptions, in their order (M12).
GROUPS = {
    "G1": "Gate builds D, N, R",
    "G2": "First start of I and every gate up to a set-up app",
    "G3": "Passkeys",
    "G4": "App checks (probe)",
    "G5": "TOTP codes",
    "G6": "Settings and Info",
    "G7": "Clock",
    "G8": "Broken entries (removing the screen lock)",
    "G9": "TalkBack",
}
APIS = (34, 37)
# Design §1: API 34's Chrome does not offer KeltKey, and API 34 has no TalkBack.
API_37_ONLY = {"G3", "G9"}
# The jobs of each group (emulator-checks-split M5, M9, T2): (part, first step, last step, expected minutes per API
# level); part "" with no steps is a whole group. The boundaries follow the steps' dependencies, and each part's setup
# (PART_SETUP in gN.py) creates the state of the steps before it (M6, design §2); the minutes are the measured
# job minutes of design §2, rounded up (T3).
PARTS = {
    "G1": [("", None, None, {34: 5, 37: 6})],
    "G2": [("", None, None, {34: 25, 37: 28})],
    "G3": [("a", 1, 9, {37: 32}), ("b", 10, 15, {37: 35}), ("c", 16, 20, {37: 32})],
    "G4": [("", None, None, {34: 10, 37: 27})],
    "G5": [("a", 1, 5, {34: 30, 37: 34}), ("b", 6, 12, {34: 31, 37: 31}), ("c", 13, 16, {34: 32, 37: 33}),
           ("d", 17, 20, {34: 34, 37: 35})],
    "G6": [("a", 1, 2, {34: 17, 37: 18}), ("b", 3, 5, {34: 23, 37: 22})],
    "G7": [("", None, None, {34: 7, 37: 25})],
    "G8": [("", None, None, {34: 11, 37: 20})],
    "G9": [("a", 1, 5, {37: 19}), ("b", 6, 10, {37: 30})],
}
# build-apk's successful manual runs, newest first (emulator-checks-run-number T1).
RUNS = "actions/workflows/build-apk.yml/runs?event=workflow_dispatch&status=success&per_page=100"
# D, N, R and I (requirements glossary; T3: R needs FAKERELEASE ticked, N NOLOG, I INSECURE) and the test apps
# (emulator-checks-split M1: TEST_APPS ticked).
ARTIFACTS = ("keltkey-dev-logging-apk", "keltkey-dev-nolog-apk", "keltkey-fakerelease-apk", "keltkey-dev-insecure-apk",
             "keltkey-test-apps")
RUN_NUMBER = re.compile(r"#?([0-9]+)")
# The build files of emulator-checks-run-number M3, as the report names them; a folder ends with "/".
BUILD_FILES = ("app/", "gradle/", "build.gradle.kts", "settings.gradle.kts", "gradle.properties")


class Refusal(Exception):
    """A reason not to start the emulator jobs, for the run's annotation."""


class NotFound(Exception):
    """The API answered 404."""


def parse_inputs(env):
    """(number, groups, apis) from the start form, number being None for an empty BUILD_RUN; Refusal naming every
    problem of the form."""
    build_run = env.get("BUILD_RUN", "").strip()
    match = RUN_NUMBER.fullmatch(build_run)
    groups = [g for g in GROUPS if env.get(g) == "true"]
    apis = [api for api in APIS if env.get(f"API_{api}") == "true"]
    problems = []
    if build_run and not match:
        problems.append(f"BUILD_RUN {build_run!r} is not a build-apk run number (164 or #164) and not empty.")
    if not groups:
        problems.append("No group is ticked: tick at least one of G1 to G9.")
    if not apis:
        problems.append("No API level is ticked: tick API 34, API 37 or both.")
    if problems:
        raise Refusal(" ".join(problems))
    return (int(match.group(1)) if match else None), groups, apis


def steps_text(first, last):
    return "all" if first is None else f"{first}–{last}"


def matrix(groups, apis):
    """One job per part of each ticked group and API level (G3 and G9 only on API 37, R2.1), ordered by expected
    minutes, then group, part and API level (emulator-checks-split M8, T3)."""
    jobs = [(minutes[api], g, part, api, steps_text(first, last))
            for g in GROUPS if g in groups for part, first, last, minutes in PARTS[g] for api in APIS
            if api in apis and api in minutes and not (g in API_37_ONLY and api != 37)]
    return [{"group": g, "part": part, "api": api, "steps": steps} for _, g, part, api, steps in sorted(jobs)]


def steps_of(group, part):
    """The step numbers of a part, or None for a whole group; ValueError for a part PARTS does not have."""
    for letter, first, last, _ in PARTS.get(group, ()):
        if letter == part:
            return None if first is None else list(range(first, last + 1))
    raise ValueError(f"{group}{part} is not a job of the parts table (plan.PARTS)")


def missing(artifacts):
    """The artifacts of ARTIFACTS that artifacts, the API's artifact list of a run, lacks, an expired one marked."""
    present = {a.get("name") for a in artifacts if not a.get("expired")}
    expired = {a.get("name") for a in artifacts if a.get("expired")}
    return [f"{name} (expired)" if name in expired else name for name in ARTIFACTS if name not in present]


def runs(fetch, repository, branch=None):
    """build-apk's successful manual runs, newest first, all pages; only those on branch when it is given."""
    query = RUNS + (f"&branch={urllib.parse.quote(branch, safe='')}" if branch is not None else "")
    page = 1
    while True:
        batch = fetch(f"repos/{repository}/{query}&page={page}").get("workflow_runs", [])
        yield from batch
        if len(batch) < 100:
            return
        page += 1


def artifacts_of(fetch, repository, run):
    return fetch(f"repos/{repository}/actions/runs/{run.get('id')}/artifacts?per_page=100").get("artifacts", [])


def find_run(fetch, repository, number, branch):
    """The build-apk run with this number, or for None the newest suitable run on branch (emulator-checks-run-number
    M1, M2, T1), as id, number, branch and commit; a Refusal naming the number or the branch."""
    if number is not None:
        run = next((r for r in runs(fetch, repository) if r.get("run_number") == number), None)
        if run is None:
            raise Refusal(f"build-apk run #{number} is not a successful manual run of build-apk in this repository.")
        lacks = missing(artifacts_of(fetch, repository, run))
        if lacks:
            raise Refusal(f"build-apk run #{number} lacks {', '.join(lacks)}. Start build-apk with NOLOG, INSECURE, "
                          f"FAKERELEASE and TEST_APPS ticked and use that run.")
    else:
        run = next((r for r in runs(fetch, repository, branch) if not missing(artifacts_of(fetch, repository, r))),
                   None)
        if run is None:
            raise Refusal(f"No suitable build-apk run on branch {branch}. A suitable run is a successful manual run of "
                          f"build-apk with NOLOG, INSECURE, FAKERELEASE and TEST_APPS ticked whose artifacts have not "
                          f"expired.")
    return {"id": str(run.get("id")), "number": str(run.get("run_number")), "branch": run.get("head_branch") or "",
            "sha": run.get("head_sha") or ""}


def differs(fetch, repository, build_sha, suite_sha):
    """The BUILD_FILES whose contents differ between the two commits, comments included (emulator-checks-run-number
    M3): the git object ids of the top-level entries, a folder's id covering everything in it; None when a commit
    cannot be read."""
    if build_sha == suite_sha:
        return []
    try:
        tops = [{entry.get("name"): entry.get("sha") for entry in fetch(f"repos/{repository}/contents/?ref={sha}")}
                for sha in (build_sha, suite_sha)]
    except NotFound:
        return None
    return [name for name in BUILD_FILES if tops[0].get(name.rstrip("/")) != tops[1].get(name.rstrip("/"))]


def gh_api(api_url, token):
    """A GET of the GitHub REST API that returns the parsed JSON; NotFound on 404."""
    def fetch(path):
        request = urllib.request.Request(f"{api_url}/{path}", headers={
            "Accept": "application/vnd.github+json", "Authorization": f"Bearer {token}",
            "X-GitHub-Api-Version": "2022-11-28"})
        try:
            with urllib.request.urlopen(request, timeout=60) as response:
                return json.load(response)
        except urllib.error.HTTPError as error:
            if error.code == 404:
                raise NotFound(path) from None
            raise
    return fetch


def summary(build, url, jobs, newest):
    """The plan's step summary. Branch and commit come from the API, so they are shown as code."""
    how = "the newest suitable run on this branch" if newest else "named by BUILD_RUN"
    lines = ["### emulator-checks plan", "",
             f"build-apk run [#{build['number']}]({url}), branch `{build['branch']}`, commit `{build['sha'][:7]}` "
             f"({how}).", ""]
    if jobs:
        lines.append(f"{len(jobs)} emulator job{'s' if len(jobs) != 1 else ''}:")
        lines += [f"- {j['group']}{j['part']} API {j['api']}: {GROUPS[j['group']]}, "
                  f"{'all steps' if j['steps'] == 'all' else 'steps ' + j['steps']}" for j in jobs]
    else:
        lines.append("No job matches the ticked groups and API levels: G3 and G9 run on API 37 only.")
    return "\n".join(lines) + "\n"


def escape_data(text):
    """Keeps a message one workflow command."""
    return text.replace("%", "%25").replace("\r", "%0D").replace("\n", "%0A")


def main(env, fetch):
    try:
        number, groups, apis = parse_inputs(env)
        repository = env["REPOSITORY"]
        build = find_run(fetch, repository, number, env["GITHUB_REF_NAME"])
        changed = differs(fetch, repository, build["sha"], env["GITHUB_SHA"])
        jobs = matrix(groups, apis)
        url = f"{env.get('GITHUB_SERVER_URL', 'https://github.com')}/{repository}/actions/runs/{build['id']}"
        if not jobs:
            print("::notice::No job matches the ticked groups and API levels: G3 and G9 run on API 37 only.")
        with open(env["GITHUB_STEP_SUMMARY"], "a", encoding="utf-8") as file:
            file.write(summary(build, url, jobs, number is None))
        # The outputs come last, so a refused start never has them.
        with open(env["GITHUB_OUTPUT"], "a", encoding="utf-8") as file:
            file.write(f"matrix={json.dumps({'include': jobs}, separators=(',', ':'))}\ncount={len(jobs)}\n"
                       f"build_id={build['id']}\nbuild_number={build['number']}\nbuild_branch={build['branch']}\n"
                       f"build_sha={build['sha']}\n"
                       f"build_differs={'unknown' if changed is None else ' '.join(changed)}\n")
        return 0
    except Refusal as error:
        message = str(error)
    except Exception as error:                      # every other failure becomes one annotation too
        message = f"The plan script failed: {error}"
        traceback.print_exc()
    print("::error::" + escape_data(message), flush=True)
    return 1


if __name__ == "__main__":
    sys.exit(main(os.environ, gh_api(os.environ.get("GITHUB_API_URL", "https://api.github.com"),
                                     os.environ.get("GH_TOKEN", ""))))
