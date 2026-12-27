#!/usr/bin/env python3
"""The reference builds: the build-apk runs that emulator-checks can use (cleanup-keeps-reference-build M2, M5).

A suitable run is a successful manual (workflow_dispatch) run of build-apk with the artifacts of D, N, R and I and the
test apps' artifact keltkey-test-apps, none expired: the runs emulator-checks can use, which cleanup-runs keeps as
reference builds.

Used by .github/workflows/emulator-checks/plan.py (imports the names below) and by
.github/workflows/cleanup-runs/cleanup-runs.sh (runs the command), so both decide with the same code.

Usage: python3 .github/scripts/reference_builds.py (no arguments)
Environment: REPOSITORY (owner/name), GH_TOKEN (actions: read), GITHUB_API_URL (optional).
Prints the id of every suitable run, one per line, newest first, and exits 0 (also with no output). On any error it
prints one ::error:: line and the traceback on standard error and exits 1. Python 3.8+ standard library only.
"""

import json
import os
import sys
import traceback
import urllib.error
import urllib.parse
import urllib.request

# build-apk's successful manual runs, newest first (emulator-checks-run-number T1).
RUNS = "actions/workflows/build-apk.yml/runs?event=workflow_dispatch&status=success&per_page=100"
# D, N, R and I (requirements glossary; T3: R needs FAKERELEASE ticked, N NOLOG, I INSECURE) and the test apps
# (emulator-checks-split M1: TEST_APPS ticked).
ARTIFACTS = ("keltkey-dev-logging-apk", "keltkey-dev-nolog-apk", "keltkey-fakerelease-apk", "keltkey-dev-insecure-apk",
             "keltkey-test-apps")


class NotFound(Exception):
    """The API answered 404."""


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


def suitable(fetch, repository, run):
    """True when run, one of runs(), has all of ARTIFACTS, none expired."""
    return not missing(artifacts_of(fetch, repository, run))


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


def escape_data(text):
    """Keeps a message one workflow command."""
    return text.replace("%", "%25").replace("\r", "%0D").replace("\n", "%0A")


def main(env, fetch):
    try:
        repository = env["REPOSITORY"]
        for run in runs(fetch, repository):
            if suitable(fetch, repository, run):
                print(str(run["id"]))
        return 0
    except Exception as error:
        print("::error::" + escape_data(f"Could not list the reference builds: {error}"), file=sys.stderr, flush=True)
        traceback.print_exc()
        return 1


if __name__ == "__main__":
    sys.exit(main(os.environ, gh_api(os.environ.get("GITHUB_API_URL", "https://api.github.com"),
                                     os.environ.get("GH_TOKEN", ""))))
