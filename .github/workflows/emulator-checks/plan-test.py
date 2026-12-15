#!/usr/bin/env python3
"""Tests .github/workflows/emulator-checks/plan.py (emulator-checks R1, R2.1, M21) with a stub fetch and temporary
GITHUB_OUTPUT and GITHUB_STEP_SUMMARY files. Run from anywhere:
python3 .github/workflows/emulator-checks/plan-test.py
"""

import contextlib
import importlib.util
import io
import json
import os
import sys
import tempfile
import unittest
from pathlib import Path

sys.dont_write_bytecode = True                  # no __pycache__ next to the scripts when run by hand
HERE = Path(__file__).resolve().parent
SPEC = importlib.util.spec_from_file_location("plan", HERE / "plan.py")
plan = importlib.util.module_from_spec(SPEC)
SPEC.loader.exec_module(plan)

REPOSITORY = "keltauth/keltkey-android"
SHA = "0123456789abcdef0123456789abcdef01234567"
ALL_ARTIFACTS = ["keltkey-dev-logging-apk", "keltkey-dev-nolog-apk", "keltkey-fakerelease-apk",
                 "keltkey-dev-insecure-apk", "keltkey-test-apps", "keltkey-dev-logging-unsigned", "reports"]


def form(build_run="123", groups=plan.GROUPS, apis=plan.APIS):
    """The start form's inputs as the runner passes them: every box as "true" or "false"."""
    env = {"BUILD_RUN": build_run, "REPOSITORY": REPOSITORY}
    env.update({g: "true" if g in groups else "false" for g in plan.GROUPS})
    env.update({f"API_{api}": "true" if api in apis else "false" for api in plan.APIS})
    return env


def run(number=123, path=".github/workflows/build-apk.yml", conclusion="success", repository=REPOSITORY):
    return {"id": number, "path": path, "conclusion": conclusion, "status": "completed", "head_branch": "main",
            "head_sha": SHA, "repository": {"full_name": repository}}


def artifacts(names=ALL_ARTIFACTS, expired=()):
    return {"artifacts": [{"name": n, "expired": n in expired} for n in names]}


def stub(the_run=None, the_artifacts=None, missing=False):
    """A fetch that answers the run and its artifacts, or 404 for every path when missing."""
    calls = []

    def fetch(path):
        calls.append(path)
        if missing:
            raise plan.NotFound(path)
        if path.endswith("/artifacts?per_page=100"):
            return the_artifacts if the_artifacts is not None else artifacts()
        return the_run if the_run is not None else run()
    fetch.calls = calls
    return fetch


class MatrixTest(unittest.TestCase):

    def test_everything_ticked(self):
        jobs = plan.matrix(list(plan.GROUPS), [34, 37])
        self.assertEqual(16, len(jobs))
        self.assertEqual({"group": "G1", "api": 34}, jobs[0])
        self.assertEqual({"group": "G9", "api": 37}, jobs[-1])
        self.assertNotIn({"group": "G3", "api": 34}, jobs)
        self.assertNotIn({"group": "G9", "api": 34}, jobs)
        self.assertEqual(jobs, sorted(jobs, key=lambda j: (int(j["group"][1:]), j["api"])))

    def test_one_group_one_api(self):
        self.assertEqual([{"group": "G6", "api": 34}], plan.matrix(["G6"], [34]))

    def test_api_37_only_group_with_api_34(self):
        self.assertEqual([], plan.matrix(["G3", "G9"], [34]))


class InputTest(unittest.TestCase):

    def refusal(self, env):
        with self.assertRaises(plan.Refusal) as caught:
            plan.parse_inputs(env)
        return str(caught.exception)

    def test_parse(self):
        self.assertEqual(("48417128109", ["G2", "G6"], [37]),
                         plan.parse_inputs(form("48417128109", ["G2", "G6"], [37])))

    def test_no_group(self):
        self.assertIn("No group is ticked", self.refusal(form(groups=[])))

    def test_no_api(self):
        self.assertIn("No API level is ticked", self.refusal(form(apis=[])))

    def test_build_run_not_a_number(self):
        for value in ["abc", "", "12 34", "12;rm", "-1", "1e5"]:
            self.assertIn("is not a run number", self.refusal(form(build_run=value)), value)

    def test_every_problem_named(self):
        reason = self.refusal(form(build_run="abc", groups=[], apis=[]))
        for part in ["is not a run number", "No group is ticked", "No API level is ticked"]:
            self.assertIn(part, reason)


class RunTest(unittest.TestCase):

    def refusal(self, the_run, the_artifacts=None):
        with self.assertRaises(plan.Refusal) as caught:
            plan.check_run(the_run, (the_artifacts or artifacts())["artifacts"], REPOSITORY)
        return str(caught.exception)

    def test_accepted(self):
        self.assertEqual({"id": "123", "branch": "main", "sha": SHA},
                         plan.check_run(run(), artifacts()["artifacts"], REPOSITORY))

    def test_any_branch_accepted(self):
        the_run = dict(run(), head_branch="emulator-checks")
        self.assertEqual("emulator-checks", plan.check_run(the_run, artifacts()["artifacts"], REPOSITORY)["branch"])

    def test_path_with_ref_accepted(self):
        the_run = run(path=".github/workflows/build-apk.yml@refs/heads/main")
        self.assertEqual("123", plan.check_run(the_run, artifacts()["artifacts"], REPOSITORY)["id"])

    def test_other_workflow(self):
        self.assertIn("is a run of .github/workflows/tests.yml, not of .github/workflows/build-apk.yml",
                      self.refusal(run(path=".github/workflows/tests.yml")))

    def test_other_repository(self):
        self.assertIn("not a run of this repository", self.refusal(run(repository="someone/fork")))

    def test_not_successful(self):
        for conclusion in ["failure", "cancelled", None]:
            self.assertIn("did not succeed", self.refusal(run(conclusion=conclusion)), conclusion)
        self.assertIn("(failure)", self.refusal(run(conclusion="failure")))

    def test_missing_fakerelease(self):
        names = [n for n in ALL_ARTIFACTS if n != "keltkey-fakerelease-apk"]
        reason = self.refusal(run(), artifacts(names))
        self.assertIn("lacks keltkey-fakerelease-apk.", reason)
        self.assertNotIn("keltkey-dev-nolog-apk", reason)

    def test_every_missing_artifact_named(self):
        reason = self.refusal(run(), artifacts(["keltkey-dev-logging-apk"]))
        self.assertIn("lacks keltkey-dev-nolog-apk, keltkey-fakerelease-apk, keltkey-dev-insecure-apk, "
                      "keltkey-test-apps.", reason)
        self.assertIn("Start build-apk with NOLOG, INSECURE, FAKERELEASE and TEST_APPS ticked", reason)

    def test_missing_test_apps(self):
        names = [n for n in ALL_ARTIFACTS if n != "keltkey-test-apps"]
        reason = self.refusal(run(), artifacts(names))
        self.assertIn("lacks keltkey-test-apps.", reason)
        self.assertIn("TEST_APPS ticked", reason)

    def test_expired_test_apps(self):
        reason = self.refusal(run(), artifacts(expired=["keltkey-test-apps"]))
        self.assertIn("lacks keltkey-test-apps (expired).", reason)

    def test_expired_artifact(self):
        reason = self.refusal(run(), artifacts(expired=["keltkey-dev-insecure-apk"]))
        self.assertIn("lacks keltkey-dev-insecure-apk (expired).", reason)


class MainTest(unittest.TestCase):

    def setUp(self):
        self.folder = tempfile.TemporaryDirectory()
        self.output = Path(self.folder.name, "output")
        self.summary = Path(self.folder.name, "summary")
        self.output.write_text("")
        self.summary.write_text("")

    def tearDown(self):
        self.folder.cleanup()

    def main(self, env, fetch):
        env = dict(env, GITHUB_OUTPUT=str(self.output), GITHUB_STEP_SUMMARY=str(self.summary),
                   GITHUB_SERVER_URL="https://github.com")
        out = io.StringIO()
        with contextlib.redirect_stdout(out):
            code = plan.main(env, fetch)
        return code, out.getvalue()

    def outputs(self):
        return dict(line.split("=", 1) for line in self.output.read_text().splitlines())

    def test_outputs(self):
        code, _ = self.main(form(groups=["G6"], apis=[34, 37]), stub())
        self.assertEqual(0, code)
        out = self.outputs()
        self.assertEqual({"include": [{"group": "G6", "api": 34}, {"group": "G6", "api": 37}]},
                         json.loads(out["matrix"]))
        self.assertEqual("2", out["count"])
        self.assertEqual("main", out["build_branch"])
        self.assertEqual(SHA, out["build_sha"])
        text = self.summary.read_text()
        self.assertIn("build-apk run [123](https://github.com/keltauth/keltkey-android/actions/runs/123)", text)
        self.assertIn("branch `main`, commit `0123456`", text)
        self.assertIn("- G6 API 34: Settings and Info", text)
        self.assertIn("- G6 API 37: Settings and Info", text)

    def test_everything_ticked(self):
        code, _ = self.main(form(), stub())
        self.assertEqual(0, code)
        self.assertEqual("16", self.outputs()["count"])
        self.assertEqual(16, len(json.loads(self.outputs()["matrix"])["include"]))

    def test_no_job_is_not_a_refusal(self):
        code, printed = self.main(form(groups=["G3"], apis=[34]), stub())
        self.assertEqual(0, code)
        self.assertEqual("0", self.outputs()["count"])
        self.assertEqual({"include": []}, json.loads(self.outputs()["matrix"]))
        self.assertIn("::notice::No job matches", printed)
        self.assertIn("G3 and G9 run on API 37 only", self.summary.read_text())

    def assert_refused(self, env, fetch, reason):
        code, printed = self.main(env, fetch)
        self.assertEqual(1, code)
        self.assertEqual("", self.output.read_text())
        self.assertEqual(1, printed.count("::error::"))
        self.assertIn(reason, printed)

    def test_refused_no_group_without_asking_the_api(self):
        fetch = stub()
        self.assert_refused(form(groups=[]), fetch, "No group is ticked")
        self.assertEqual([], fetch.calls)

    def test_refused_no_api(self):
        self.assert_refused(form(apis=[]), stub(), "No API level is ticked")

    def test_refused_build_run(self):
        self.assert_refused(form(build_run="abc"), stub(), "BUILD_RUN 'abc' is not a run number")
        self.output.write_text("")
        self.assert_refused(form(build_run=""), stub(), "BUILD_RUN '' is not a run number")

    def test_refused_unknown_run(self):
        self.assert_refused(form(), stub(missing=True), "Run 123 is not a run of this repository.")

    def test_refused_other_workflow(self):
        self.assert_refused(form(), stub(run(path=".github/workflows/tests.yml")), "not of .github/workflows/build-apk.yml")

    def test_refused_failed_run(self):
        self.assert_refused(form(), stub(run(conclusion="failure")), "did not succeed (failure)")

    def test_refused_missing_artifact(self):
        names = [n for n in ALL_ARTIFACTS if n != "keltkey-fakerelease-apk"]
        self.assert_refused(form(), stub(the_artifacts=artifacts(names)), "lacks keltkey-fakerelease-apk")

    def test_refused_expired_artifact(self):
        self.assert_refused(form(), stub(the_artifacts=artifacts(expired=["keltkey-dev-nolog-apk"])),
                            "lacks keltkey-dev-nolog-apk (expired)")

    def test_refused_missing_test_apps(self):
        names = [n for n in ALL_ARTIFACTS if n != "keltkey-test-apps"]
        self.assert_refused(form(), stub(the_artifacts=artifacts(names)), "lacks keltkey-test-apps")

    def test_refused_expired_test_apps(self):
        self.assert_refused(form(), stub(the_artifacts=artifacts(expired=["keltkey-test-apps"])),
                            "lacks keltkey-test-apps (expired)")

    def test_refused_other_repository(self):
        self.assert_refused(form(), stub(run(repository="someone/fork")), "not a run of this repository")

    def test_other_failure_is_one_annotation(self):
        def broken(path):
            raise OSError("network down")
        self.assert_refused(form(), broken, "The plan script failed: network down")


if __name__ == "__main__":
    unittest.main(verbosity=2)
