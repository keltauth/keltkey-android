#!/usr/bin/env python3
"""Tests .github/workflows/emulator-checks/plan.py (emulator-checks R1, R2.1, M21; emulator-checks-split T2, T3,
T5: the parts, their order and the refusal) with a stub fetch and temporary GITHUB_OUTPUT and GITHUB_STEP_SUMMARY
files; the steps of g1.py ... g9.py are read as text. Run from anywhere:
python3 .github/workflows/emulator-checks/plan-test.py
"""

import contextlib
import importlib.util
import io
import json
import os
import re
import sys
import tempfile
import unittest
import unittest.mock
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


def step_numbers(group):
    """The step numbers of gN.py's STEPS, read from its 'Step(N,' lines (no import: the modules need a device)."""
    text = (HERE / f"g{group[1]}.py").read_text(encoding="utf-8")
    return sorted(int(n) for n in re.findall(r"^\s*Step\((\d+),", text, re.M))


def key(job):
    return job["group"] + job["part"], job["api"]


class MatrixTest(unittest.TestCase):

    def test_parts_named_after_their_group(self):
        names = {g: [part for part, _, _, _ in plan.PARTS[g]] for g in plan.GROUPS}
        self.assertEqual({"G1": [""], "G2": [""], "G3": ["a", "b", "c"], "G4": [""], "G5": ["a", "b", "c", "d"],
                          "G6": ["a", "b"], "G7": [""], "G8": [""], "G9": ["a", "b"]}, names)

    def test_every_step_of_a_split_group_in_exactly_one_part(self):
        for group in ("G3", "G5", "G6", "G9"):
            steps = step_numbers(group)
            self.assertTrue(steps, group)
            parts = [plan.steps_of(group, part) for part, _, _, _ in plan.PARTS[group]]
            self.assertEqual(steps, sorted(n for numbers in parts for n in numbers), group)
            self.assertEqual(len(steps), len(set(steps)), group)

    def test_whole_groups(self):
        for group in ("G1", "G2", "G4", "G7", "G8"):
            self.assertIsNone(plan.steps_of(group, ""), group)
            self.assertTrue(step_numbers(group), group)

    def test_steps_of_an_unknown_part(self):
        for group, part in (("G5", "e"), ("G5", ""), ("G1", "a"), ("G0", "")):
            with self.assertRaises(ValueError):
                plan.steps_of(group, part)

    def test_everything_ticked(self):
        jobs = plan.matrix(list(plan.GROUPS), [34, 37])
        self.assertEqual(27, len(jobs))
        self.assertEqual({"group": "G1", "part": "", "api": 34, "steps": "all"}, jobs[0])
        self.assertIn({"group": "G5", "part": "c", "api": 34, "steps": "13–16"}, jobs)
        self.assertEqual(len(jobs), len({key(j) for j in jobs}))
        for group in ("G3", "G9"):
            self.assertEqual([], [j for j in jobs if j["group"] == group and j["api"] == 34])

    def test_shortest_first_with_ties_by_group_part_api(self):
        jobs = plan.matrix(list(plan.GROUPS), [34, 37])
        minutes = {(g + part, api): m[api] for g in plan.GROUPS for part, _, _, m in plan.PARTS[g] for api in m}
        order = [(minutes[key(j)], j["group"], j["part"], j["api"]) for j in jobs]
        self.assertEqual(sorted(order), order)

    def test_tie_rule(self):
        parts = {"G6": [("a", 1, 2, {34: 20, 37: 20}), ("b", 3, 5, {34: 20, 37: 20})],
                 "G8": [("", None, None, {34: 10, 37: 20})]}
        with unittest.mock.patch.dict(plan.PARTS, parts):
            jobs = plan.matrix(["G8", "G6"], [34, 37])
        self.assertEqual([("G8", 34), ("G6a", 34), ("G6a", 37), ("G6b", 34), ("G6b", 37), ("G8", 37)],
                         [key(j) for j in jobs])

    def test_one_group_runs_all_its_parts(self):
        jobs = plan.matrix(["G5"], [34, 37])
        self.assertEqual(8, len(jobs))
        self.assertEqual({("G5" + p, api) for p in "abcd" for api in (34, 37)}, {key(j) for j in jobs})

    def test_one_group_one_api(self):
        self.assertEqual([{"group": "G1", "part": "", "api": 34, "steps": "all"}], plan.matrix(["G1"], [34]))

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
        code, _ = self.main(form(groups=["G6", "G1"], apis=[34, 37]), stub())
        self.assertEqual(0, code)
        out = self.outputs()
        self.assertEqual({"include": plan.matrix(["G1", "G6"], [34, 37])}, json.loads(out["matrix"]))
        self.assertEqual("6", out["count"])
        self.assertEqual("main", out["build_branch"])
        self.assertEqual(SHA, out["build_sha"])
        text = self.summary.read_text()
        self.assertIn("build-apk run [123](https://github.com/keltauth/keltkey-android/actions/runs/123)", text)
        self.assertIn("branch `main`, commit `0123456`", text)
        self.assertIn("6 emulator jobs:", text)
        self.assertIn("- G1 API 34: Gate builds D, N, R, all steps", text)
        self.assertIn("- G6a API 34: Settings and Info, steps 1–2", text)
        self.assertIn("- G6b API 37: Settings and Info, steps 3–5", text)
        self.assertLess(text.index("- G1 API 37:"), text.index("- G6a API 34:"))

    def test_everything_ticked(self):
        code, _ = self.main(form(), stub())
        self.assertEqual(0, code)
        self.assertEqual("27", self.outputs()["count"])
        self.assertEqual(27, len(json.loads(self.outputs()["matrix"])["include"]))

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
