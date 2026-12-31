#!/usr/bin/env python3
"""Tests .github/workflows/emulator-checks/plan.py (emulator-checks R1, R2.1, M21; emulator-checks-split T2, T3,
T5: the parts, their order and the refusal; emulator-checks-run-number M1-M3, T1: the run by its number or the newest
one, and the build files that differ) with a stub fetch and temporary GITHUB_OUTPUT and GITHUB_STEP_SUMMARY
files; the steps of g1.py ... g9.py are read as text. It also tests how ui.py parses a dump of the active window
and one of all windows. Run from anywhere:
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
import urllib.parse
from pathlib import Path

sys.dont_write_bytecode = True                  # no __pycache__ next to the scripts when run by hand
HERE = Path(__file__).resolve().parent
SPEC = importlib.util.spec_from_file_location("plan", HERE / "plan.py")
plan = importlib.util.module_from_spec(SPEC)
SPEC.loader.exec_module(plan)
UI_SPEC = importlib.util.spec_from_file_location("ui", HERE / "ui.py")
ui = importlib.util.module_from_spec(UI_SPEC)
UI_SPEC.loader.exec_module(ui)

REPOSITORY = "keltauth/keltkey-android"
SHA = "0123456789abcdef0123456789abcdef01234567"
SUITE_SHA = "89abcdef0123456789abcdef0123456789abcdef"
ALL_ARTIFACTS = ["keltkey-dev-logging-apk", "keltkey-dev-nolog-apk", "keltkey-fakerelease-apk",
                 "keltkey-dev-insecure-apk", "keltkey-test-apps", "keltkey-dev-logging-unsigned", "reports"]
RUNS_PATH = (f"repos/{REPOSITORY}/actions/workflows/build-apk.yml/runs"
             f"?event=workflow_dispatch&status=success&per_page=100")
TOP = [{"name": "app", "sha": "a1"}, {"name": "gradle", "sha": "b1"}, {"name": "build.gradle.kts", "sha": "c1"},
       {"name": "settings.gradle.kts", "sha": "d1"}, {"name": "gradle.properties", "sha": "e1"},
       {"name": "README.md", "sha": "f1"}]


def form(build_run="#123", groups=plan.GROUPS, apis=plan.APIS, branch="emulator-checks-run-number"):
    """The start form's inputs as the runner passes them: every box as "true" or "false"."""
    env = {"BUILD_RUN": build_run, "REPOSITORY": REPOSITORY, "GITHUB_REF_NAME": branch, "GITHUB_SHA": SUITE_SHA}
    env.update({g: "true" if g in groups else "false" for g in plan.GROUPS})
    env.update({f"API_{api}": "true" if api in apis else "false" for api in plan.APIS})
    return env


def run(number=123, run_id=None, branch="main", sha=SHA):
    return {"id": run_id or 49000000000 + number, "run_number": number, "path": ".github/workflows/build-apk.yml",
            "conclusion": "success", "status": "completed", "head_branch": branch, "head_sha": sha}


def artifacts(names=ALL_ARTIFACTS, expired=()):
    return {"artifacts": [{"name": n, "expired": n in expired} for n in names]}


def stub(runs=None, artifacts_of=None, tops=None):
    """A fetch that answers build-apk's run list (newest first, 100 a page, filtered by &branch=), each run's
    artifacts (artifacts_of by run id, all of them by default) and a commit's top-level entries (tops by commit, TOP
    by default); 404 for a commit tops maps to None."""
    runs = [run()] if runs is None else runs
    artifacts_of, tops = artifacts_of or {}, tops or {}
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
        match = re.fullmatch(rf"repos/{REPOSITORY}/contents/\?ref=([0-9a-f]+)", path)
        if match:
            top = tops.get(match.group(1), TOP)
            if top is None:
                raise plan.NotFound(path)
            return top
        raise AssertionError(f"unexpected path {path}")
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
        self.assertEqual({"G1": [""], "G2": [""], "G3": ["a", "b", "c"], "G4": [""], "G5": ["a", "b", "c", "d", "e"],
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
        for group, part in (("G5", "f"), ("G5", ""), ("G1", "a"), ("G0", "")):
            with self.assertRaises(ValueError):
                plan.steps_of(group, part)

    def test_everything_ticked(self):
        jobs = plan.matrix(list(plan.GROUPS), [34, 37])
        self.assertEqual(29, len(jobs))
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
        self.assertEqual(10, len(jobs))
        self.assertEqual({("G5" + p, api) for p in "abcde" for api in (34, 37)}, {key(j) for j in jobs})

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
        self.assertEqual((164, ["G2", "G6"], [37]), plan.parse_inputs(form("164", ["G2", "G6"], [37])))
        self.assertEqual(164, plan.parse_inputs(form("#164"))[0])
        self.assertEqual(164, plan.parse_inputs(form(" #164 "))[0])

    def test_empty_is_the_newest(self):
        self.assertIsNone(plan.parse_inputs(form(""))[0])
        self.assertIsNone(plan.parse_inputs(form("  "))[0])

    def test_no_group(self):
        self.assertIn("No group is ticked", self.refusal(form(groups=[])))

    def test_no_api(self):
        self.assertIn("No API level is ticked", self.refusal(form(apis=[])))

    def test_build_run_not_a_number(self):
        for value in ["abc", "##164", "# 164", "164#", "12 34", "12;rm", "-1", "1e5"]:
            self.assertIn("is not a build-apk run number (164 or #164)", self.refusal(form(build_run=value)), value)

    def test_every_problem_named(self):
        reason = self.refusal(form(build_run="abc", groups=[], apis=[]))
        for part in ["is not a build-apk run number", "No group is ticked", "No API level is ticked"]:
            self.assertIn(part, reason)


class FindRunTest(unittest.TestCase):

    def find(self, fetch, number=123, branch="emulator-checks-run-number"):
        return plan.find_run(fetch, REPOSITORY, number, branch)

    def refusal(self, fetch, number=123, branch="emulator-checks-run-number"):
        with self.assertRaises(plan.Refusal) as caught:
            self.find(fetch, number, branch)
        return str(caught.exception)

    def test_by_number_on_any_branch(self):
        fetch = stub([run(125, branch="other"), run(124), run(123, branch="main"), run(122)])
        self.assertEqual({"id": "49000000123", "number": "123", "branch": "main", "sha": SHA}, self.find(fetch))
        self.assertTrue(all("&branch=" not in path for path in fetch.calls))

    def test_by_number_on_a_later_page(self):
        fetch = stub([run(n) for n in range(300, 50, -1)])
        self.assertEqual("164", self.find(fetch, 164)["number"])
        self.assertIn(RUNS_PATH + "&page=2", fetch.calls)

    def test_unknown_number(self):
        fetch = stub([run(n) for n in range(250, 50, -1)])
        self.assertEqual("build-apk run #1 is not a successful manual run of build-apk in this repository.",
                         self.refusal(fetch, 1))
        self.assertEqual([RUNS_PATH + "&page=1", RUNS_PATH + "&page=2", RUNS_PATH + "&page=3"], fetch.calls)

    def test_number_lacks_fakerelease(self):
        names = [n for n in ALL_ARTIFACTS if n != "keltkey-fakerelease-apk"]
        reason = self.refusal(stub(artifacts_of={49000000123: artifacts(names)}))
        self.assertIn("build-apk run #123 lacks keltkey-fakerelease-apk.", reason)
        self.assertNotIn("keltkey-dev-nolog-apk", reason)

    def test_number_lacks_every_artifact_named(self):
        reason = self.refusal(stub(artifacts_of={49000000123: artifacts(["keltkey-dev-logging-apk"])}))
        self.assertIn("lacks keltkey-dev-nolog-apk, keltkey-fakerelease-apk, keltkey-dev-insecure-apk, "
                      "keltkey-test-apps.", reason)
        self.assertIn("Start build-apk with NOLOG, INSECURE, FAKERELEASE and TEST_APPS ticked", reason)

    def test_number_expired_test_apps(self):
        reason = self.refusal(stub(artifacts_of={49000000123: artifacts(expired=["keltkey-test-apps"])}))
        self.assertIn("build-apk run #123 lacks keltkey-test-apps (expired).", reason)

    def test_newest_suitable_on_the_branch(self):
        branch = "emulator-checks-run-number"
        fetch = stub([run(130, branch="main"), run(129, branch=branch), run(128, branch=branch),
                      run(127, branch=branch)],
                     artifacts_of={49000000129: artifacts(expired=["keltkey-dev-nolog-apk"])})
        self.assertEqual({"id": "49000000128", "number": "128", "branch": branch, "sha": SHA},
                         self.find(fetch, None, branch))
        self.assertEqual(RUNS_PATH + "&branch=emulator-checks-run-number&page=1", fetch.calls[0])
        self.assertNotIn(f"repos/{REPOSITORY}/actions/runs/49000000130/artifacts?per_page=100", fetch.calls)
        self.assertNotIn(f"repos/{REPOSITORY}/actions/runs/49000000127/artifacts?per_page=100", fetch.calls)

    def test_branch_name_is_quoted(self):
        fetch = stub([run(5, branch="fix/a&b")])
        self.assertEqual("5", self.find(fetch, None, "fix/a&b")["number"])
        self.assertEqual(RUNS_PATH + "&branch=fix%2Fa%26b&page=1", fetch.calls[0])

    def test_no_suitable_run_on_the_branch(self):
        names = [n for n in ALL_ARTIFACTS if n != "keltkey-test-apps"]
        fetch = stub([run(130, branch="main"), run(129, branch="topic")], artifacts_of={49000000129: artifacts(names)})
        reason = self.refusal(fetch, None, "topic")
        self.assertTrue(reason.startswith("No suitable build-apk run on branch topic."), reason)
        self.assertIn("NOLOG, INSECURE, FAKERELEASE and TEST_APPS ticked", reason)
        self.assertEqual("No suitable build-apk run on branch main.",
                         self.refusal(stub([run(3, branch="topic")]), None, "main").split(" A suitable")[0])


class DiffersTest(unittest.TestCase):

    def test_same_commit_asks_nothing(self):
        fetch = stub()
        self.assertEqual([], plan.differs(fetch, REPOSITORY, SHA, SHA))
        self.assertEqual([], fetch.calls)

    def test_same_files(self):
        self.assertEqual([], plan.differs(stub(), REPOSITORY, SHA, SUITE_SHA))

    def test_changed_build_files(self):
        changed = [dict(e, sha="x") if e["name"] in ("app", "settings.gradle.kts", "README.md") else e for e in TOP]
        self.assertEqual(["app/", "settings.gradle.kts"],
                         plan.differs(stub(tops={SUITE_SHA: changed}), REPOSITORY, SHA, SUITE_SHA))

    def test_added_file(self):
        without = [e for e in TOP if e["name"] != "gradle.properties"]
        self.assertEqual(["gradle.properties"],
                         plan.differs(stub(tops={SHA: without}), REPOSITORY, SHA, SUITE_SHA))

    def test_unreadable_commit(self):
        self.assertIsNone(plan.differs(stub(tops={SHA: None}), REPOSITORY, SHA, SUITE_SHA))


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
        self.assertEqual("49000000123", out["build_id"])
        self.assertEqual("123", out["build_number"])
        self.assertEqual("main", out["build_branch"])
        self.assertEqual(SHA, out["build_sha"])
        self.assertEqual("", out["build_differs"])
        text = self.summary.read_text()
        self.assertIn("build-apk run [#123](https://github.com/keltauth/keltkey-android/actions/runs/49000000123)",
                      text)
        self.assertIn("branch `main`, commit `0123456` (named by BUILD_RUN)", text)
        self.assertIn("6 emulator jobs:", text)
        self.assertIn("- G1 API 34: Gate builds D, N, R, all steps", text)
        self.assertIn("- G6a API 34: Settings and Info, steps 1–2", text)
        self.assertIn("- G6b API 37: Settings and Info, steps 3–5", text)
        self.assertLess(text.index("- G1 API 37:"), text.index("- G6a API 34:"))

    def test_newest_run(self):
        fetch = stub([run(124, branch="main"), run(123, branch="emulator-checks-run-number")])
        code, _ = self.main(form(""), fetch)
        self.assertEqual(0, code)
        self.assertEqual(("49000000123", "123"), (self.outputs()["build_id"], self.outputs()["build_number"]))
        self.assertIn("branch `emulator-checks-run-number`, commit `0123456` (the newest suitable run on this "
                      "branch)", self.summary.read_text())

    def test_build_differs(self):
        changed = [dict(e, sha="x") if e["name"] in ("app", "gradle") else e for e in TOP]
        code, _ = self.main(form(), stub(tops={SUITE_SHA: changed}))
        self.assertEqual(0, code)
        self.assertEqual("app/ gradle/", self.outputs()["build_differs"])

    def test_build_differs_unknown(self):
        code, _ = self.main(form(), stub(tops={SHA: None}))
        self.assertEqual(0, code)
        self.assertEqual("unknown", self.outputs()["build_differs"])

    def test_everything_ticked(self):
        code, _ = self.main(form(), stub())
        self.assertEqual(0, code)
        self.assertEqual("29", self.outputs()["count"])
        self.assertEqual(29, len(json.loads(self.outputs()["matrix"])["include"]))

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
        fetch = stub()
        self.assert_refused(form(build_run="abc"), fetch, "BUILD_RUN 'abc' is not a build-apk run number")
        self.assertEqual([], fetch.calls)

    def test_refused_unknown_number(self):
        self.assert_refused(form(build_run="#1"), stub(),
                            "build-apk run #1 is not a successful manual run of build-apk")

    def test_refused_no_run_on_the_branch(self):
        self.assert_refused(form(build_run="", branch="topic"), stub(), "No suitable build-apk run on branch topic.")

    def test_refused_missing_artifact(self):
        names = [n for n in ALL_ARTIFACTS if n != "keltkey-fakerelease-apk"]
        self.assert_refused(form(), stub(artifacts_of={49000000123: artifacts(names)}),
                            "build-apk run #123 lacks keltkey-fakerelease-apk")

    def test_refused_expired_artifact(self):
        self.assert_refused(form(), stub(artifacts_of={49000000123: artifacts(expired=["keltkey-dev-nolog-apk"])}),
                            "lacks keltkey-dev-nolog-apk (expired)")

    def test_refused_missing_test_apps(self):
        names = [n for n in ALL_ARTIFACTS if n != "keltkey-test-apps"]
        self.assert_refused(form(), stub(artifacts_of={49000000123: artifacts(names)}), "lacks keltkey-test-apps")

    def test_other_failure_is_one_annotation(self):
        def broken(path):
            raise OSError("network down")
        self.assert_refused(form(), broken, "The plan script failed: network down")


APP_NODES = ('<node index="0" text="" class="android.widget.FrameLayout" package="app.keltkey.dev" '
             'bounds="[0,0][1080,2400]"><node index="0" text="Issuer" class="android.widget.EditText" '
             'package="app.keltkey.dev" focused="true" bounds="[42,600][1038,750]" /></node>')


class DumpTest(unittest.TestCase):

    def test_active_window(self):
        s = ui.Screen(f"<?xml version='1.0' encoding='UTF-8' standalone='yes' ?><hierarchy rotation=\"0\">"
                      f"{APP_NODES}</hierarchy>")
        self.assertEqual([(n.cls, n.depth) for n in s.nodes],
                         [("android.widget.FrameLayout", 0), ("android.widget.EditText", 1)])
        self.assertEqual(s.first(text="Issuer").cy, 675)

    def test_all_windows(self):
        toolbar = ('<node index="0" class="android.widget.LinearLayout" package="app.keltkey.dev" '
                   'bounds="[42,480][700,590]"><node index="0" text="Copy" class="android.widget.Button" '
                   'package="app.keltkey.dev" clickable="true" bounds="[42,480][250,590]" /><node index="1" '
                   'text="Cut" class="android.widget.Button" package="app.keltkey.dev" clickable="true" '
                   'bounds="[250,480][450,590]" /></node>')
        ime = ('<node index="0" text="Paste" class="android.widget.Button" package="com.android.inputmethod" '
               'bounds="[0,1800][300,1900]" />')
        s = ui.Screen("<?xml version='1.0' encoding='UTF-8' standalone='yes' ?><displays><display id=\"0\">"
                      f"<window index=\"0\" title=\"KeltKey\" active=\"true\">{APP_NODES}</window>"
                      f"<window index=\"1\" active=\"false\">{toolbar}</window>"
                      f"<window index=\"2\" title=\"Keyboard\" active=\"false\">{ime}</window>"
                      "</display></displays>")
        self.assertEqual([n.label for n in s.nodes if n.label], ["Issuer", "Copy", "Cut", "Paste"])
        self.assertEqual(s.first(text="Cut", pkg="app.keltkey.dev").cx, 350)
        self.assertEqual([n.depth for n in s.nodes], [0, 1, 0, 1, 1, 0])
        self.assertIsNone(s.first(text="Paste", pkg="app.keltkey.dev"))


if __name__ == "__main__":
    unittest.main(verbosity=2)
