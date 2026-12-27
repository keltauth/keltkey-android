#!/usr/bin/env python3
"""Tests .github/scripts/reference_builds.py (cleanup-keeps-reference-build M2, M5, T5: the definition of a suitable
build-apk run, the run listing and the command that prints the ids) with a stub fetch, and that
.github/workflows/emulator-checks/plan.py uses the module instead of a copy. Run from anywhere:
python3 .github/scripts/reference-builds-test.py
"""

import contextlib
import importlib.util
import io
import re
import sys
import unittest
import urllib.parse
from pathlib import Path

sys.dont_write_bytecode = True                  # no __pycache__ next to the scripts when run by hand
HERE = Path(__file__).resolve().parent
SPEC = importlib.util.spec_from_file_location("reference_builds", HERE / "reference_builds.py")
rb = importlib.util.module_from_spec(SPEC)
sys.modules["reference_builds"] = rb            # plan.py imports the module by name: the same object (case 6)
SPEC.loader.exec_module(rb)

REPOSITORY = "keltauth/keltkey-android"
FIVE = ["keltkey-dev-logging-apk", "keltkey-dev-nolog-apk", "keltkey-fakerelease-apk", "keltkey-dev-insecure-apk",
        "keltkey-test-apps"]
ALL_ARTIFACTS = FIVE + ["keltkey-dev-logging-unsigned", "reports"]
RUNS_PATH = f"repos/{REPOSITORY}/actions/workflows/build-apk.yml/runs?event=workflow_dispatch&status=success&per_page=100"


def run(number, branch="main"):
    return {"id": 49000000000 + number, "run_number": number, "head_branch": branch}


def artifacts(names=ALL_ARTIFACTS, expired=()):
    return {"artifacts": [{"name": n, "expired": n in expired} for n in names]}


def stub(runs, artifacts_of=None):
    """A fetch that answers the run list (newest first, 100 a page, filtered by &branch=) and each run's artifacts
    (artifacts_of by run id, all of them by default)."""
    artifacts_of = artifacts_of or {}
    calls = []

    def fetch(path):
        calls.append(path)
        if path.startswith(RUNS_PATH):
            query = urllib.parse.parse_qs(urllib.parse.urlsplit(path).query)
            page = int(query["page"][0])
            listed = [r for r in runs if "branch" not in query or r["head_branch"] == query["branch"][0]]
            return {"total_count": len(listed), "workflow_runs": listed[(page - 1) * 100:page * 100]}
        match = re.fullmatch(rf"repos/{REPOSITORY}/actions/runs/(\d+)/artifacts\?per_page=100", path)
        if match:
            return artifacts_of.get(int(match.group(1)), artifacts())
        raise AssertionError(f"unexpected path {path}")
    fetch.calls = calls
    return fetch


def command(env, fetch):
    """(exit code, standard output, standard error) of main()."""
    out, err = io.StringIO(), io.StringIO()
    with contextlib.redirect_stdout(out), contextlib.redirect_stderr(err):
        code = rb.main(env, fetch)
    return code, out.getvalue(), err.getvalue()


class ReferenceBuildsTest(unittest.TestCase):

    def test_artifacts(self):
        self.assertEqual(tuple(FIVE), rb.ARTIFACTS)

    def test_suitable(self):
        r = run(1)
        self.assertTrue(rb.suitable(stub([r]), REPOSITORY, r))
        for name in FIVE:
            without = stub([r], {r["id"]: artifacts([n for n in ALL_ARTIFACTS if n != name])})
            self.assertFalse(rb.suitable(without, REPOSITORY, r), name)
            expired = stub([r], {r["id"]: artifacts(expired=(name,))})
            self.assertFalse(rb.suitable(expired, REPOSITORY, r), name)

    def test_runs_pages_and_branch(self):
        fetch = stub([run(n) for n in range(250, 0, -1)])
        self.assertEqual(250, len(list(rb.runs(fetch, REPOSITORY))))
        self.assertEqual([1, 2, 3], [int(re.search(r"&page=(\d+)", p).group(1)) for p in fetch.calls])
        fetch = stub([run(1, "a/b")])
        self.assertEqual(1, len(list(rb.runs(fetch, REPOSITORY, "a/b"))))
        self.assertIn("&branch=a%2Fb&page=1", fetch.calls[0])

    def test_command_prints_the_suitable_ids(self):
        runs = [run(5, "main"), run(4, "other"), run(3, "main"), run(2, "other"), run(1, "main")]
        lacking = {run(4)["id"]: artifacts(FIVE[:4]), run(1)["id"]: artifacts(expired=("keltkey-test-apps",))}
        code, out, err = command({"REPOSITORY": REPOSITORY}, stub(runs, lacking))
        self.assertEqual((0, f"{run(5)['id']}\n{run(3)['id']}\n{run(2)['id']}\n", ""), (code, out, err))
        none = {r["id"]: artifacts(FIVE[:1]) for r in runs}
        self.assertEqual((0, "", ""), command({"REPOSITORY": REPOSITORY}, stub(runs, none)))

    def test_command_errors(self):
        def failing(path):
            raise OSError("boom 100%")
        for env, fetch in (({"REPOSITORY": REPOSITORY}, failing), ({}, stub([run(1)]))):
            code, out, err = command(env, fetch)
            self.assertEqual((1, ""), (code, out))
            self.assertTrue(err.startswith("::error::Could not list the reference builds: "), err)
        self.assertIn("boom 100%25", command({"REPOSITORY": REPOSITORY}, failing)[2].splitlines()[0])

    def test_plan_uses_the_module(self):
        path = HERE.parent / "workflows" / "emulator-checks" / "plan.py"
        spec = importlib.util.spec_from_file_location("plan", path)
        plan = importlib.util.module_from_spec(spec)
        spec.loader.exec_module(plan)
        for name in ("suitable", "runs", "missing", "ARTIFACTS", "RUNS"):
            self.assertIs(getattr(rb, name), getattr(plan, name), name)


if __name__ == "__main__":
    unittest.main()
