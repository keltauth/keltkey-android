#!/usr/bin/env python3
"""Tests .github/workflows/emulator-checks/report.py (emulator-checks R4.2, M15, M21; emulator-checks-split M9, T5:
one line per part; emulator-checks-run-number M3: the run's number and the warning) with job reports in a temporary
folder. Run from anywhere: python3 .github/workflows/emulator-checks/report-test.py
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
SPEC = importlib.util.spec_from_file_location("report", HERE / "report.py")
report = importlib.util.module_from_spec(SPEC)
SPEC.loader.exec_module(report)

SHA = "0123456789abcdef0123456789abcdef01234567"
SUITE_SHA = "89abcdef0123456789abcdef0123456789abcdef"
BUILD = {"id": "48417128109", "number": "164", "given": "#164", "branch": "main", "sha": SHA,
         "url": "https://github.com/keltauth/keltkey-android/actions/runs/48417128109", "differs": [],
         "suite_sha": SUITE_SHA}


def step(number, checks, result, reason=""):
    return {"step": number, "checks": checks, "title": f"step {number}", "result": result, "reason": reason,
            "observations": []}


def job(group, api, status="finished", steps=(), setup=("passed", ""), feasibility=None, part=""):
    return {"group": group, "part": part, "api": api, "build_run": BUILD["id"], "status": status,
            "setup": {"result": setup[0], "reason": setup[1]}, "feasibility": feasibility or {}, "steps": list(steps)}


G1_34 = job("G1", 34, steps=[step("1", ["299"], "passed"), step("2", ["293"], "passed"),
                             step("3", ["410"], "known behaviour", "API 34: Android 14 shows no gear"),
                             step("5", ["new"], "not on this API", "API 34's Chrome does not offer KeltKey")])
G6_37 = job("G6", 37, steps=[step("1", ["178"], "passed"), step("2", ["179", "195", "205"], "failed",
                                                                    "expected the Info tab; seen tabs ['KeltKey']"),
                             step("3", ["180", "329"], "blocked", "waits for step 2 (step 2: failed)")],
            feasibility={"F9": {"holds": True, "evidence": "KeltKey offered | webauthn.io answered"}})
G2_34 = job("G2", 34, status="setup failed", setup=("failed", "install D: INSTALL_FAILED"))
G5_37 = job("G5", 37, status="running", steps=[step("1", ["408", "134"], "passed")])
MATRIX = [{"group": "G1", "api": 34}, {"group": "G2", "api": 34}, {"group": "G5", "api": 37},
          {"group": "G6", "api": 37}, {"group": "G8", "api": 34}]
REPORTS = {("G1", 34): G1_34, ("G2", 34): G2_34, ("G5", 37): G5_37, ("G6", 37): G6_37}


class SummariseTest(unittest.TestCase):

    def setUp(self):
        self.text, self.data = report.summarise(MATRIX, REPORTS, "success", BUILD)

    def line(self, start):
        hits = [ln for ln in self.text.splitlines() if ln.startswith(start)]
        self.assertEqual(1, len(hits), start)
        return hits[0]

    def test_header_names_run_branch_and_commit(self):
        self.assertIn("build-apk run [#164](https://github.com/keltauth/keltkey-android/actions/runs/48417128109)"
                      ", branch `main`, commit `0123456`.", self.text)
        self.assertNotIn("Warning", self.text)

    def test_one_line_per_job_with_counts(self):
        self.assertEqual("| Job | Status | passed | known behaviour | failed | blocked | not feasible | site unavailable | "
                         "not on this API |",
                         self.line("| Job "))
        self.assertEqual("| G1 API 34 | finished | 2 | 1 | 0 | 0 | 0 | 0 | 1 |", self.line("| G1 API 34"))
        self.assertEqual("| G6 API 37 | finished | 1 | 0 | 1 | 1 | 0 | 0 | 0 |", self.line("| G6 API 37"))
        self.assertEqual(5, len([ln for ln in self.text.splitlines() if ln.startswith("| G")]))

    def test_setup_failed(self):
        self.assertEqual("| G2 API 34 | setup failed: install D: INSTALL_FAILED | 0 | 0 | 0 | 0 | 0 | 0 | 0 |",
                         self.line("| G2 API 34"))

    def test_running_report_did_not_finish(self):
        self.assertEqual("| G5 API 37 | did not finish (failed or cancelled) | 1 | 0 | 0 | 0 | 0 | 0 | 0 |",
                         self.line("| G5 API 37"))

    def test_missing_report(self):
        self.assertEqual("| G8 API 34 | no report: failed, cancelled or not started | 0 | 0 | 0 | 0 | 0 | 0 | 0 |",
                         self.line("| G8 API 34"))

    def test_not_passed_list(self):
        self.assertIn("- G1 API 34 step 5 (new): not on this API: API 34's Chrome does not offer KeltKey", self.text)
        self.assertIn("- G6 API 37 step 2 (179, 195, 205): failed: expected the Info tab; seen tabs ['KeltKey']",
                      self.text)
        self.assertIn("- G6 API 37 step 3 (180, 329): blocked: waits for step 2 (step 2: failed)", self.text)
        self.assertEqual(4, len(self.data["not_passed"]))
        self.assertNotIn("step 1 (178)", self.text)

    def test_known_behaviour_is_listed_with_its_reason(self):
        self.assertIn("- G1 API 34 step 3 (410): known behaviour: API 34: Android 14 shows no gear", self.text)
        self.assertEqual({"passed": 2, "known behaviour": 1, "failed": 0, "blocked": 0, "not feasible": 0,
                          "site unavailable": 0, "not on this API": 1}, self.data["jobs"][0]["counts"])

    def test_setup_without_the_passkey(self):
        rep = job("G6", 37, steps=[step("1", ["178"], "passed")])
        rep["setup"]["without"] = "the setup ran without the webauthn.io passkey: webauthn.io does not answer"
        text, data = report.summarise([{"group": "G6", "api": 37}], {("G6", 37): rep}, "success", BUILD)
        self.assertIn("| G6 API 37 | finished; the setup ran without the webauthn.io passkey: webauthn.io does not "
                      "answer | 1 |", text)
        self.assertTrue(data["jobs"][0]["status"].startswith("finished; the setup ran without"))

    def test_feasibility(self):
        self.assertIn("- G6 API 37: F9 holds: KeltKey offered \\| webauthn.io answered", self.text)

    def test_data(self):
        self.assertEqual(BUILD, self.data["build_run"])
        self.assertEqual("success", self.data["plan"])
        self.assertEqual([("G1", 34), ("G2", 34), ("G5", 37), ("G6", 37), ("G8", 34)],
                         [(j["group"], j["api"]) for j in self.data["jobs"]])
        self.assertEqual(report.NO_REPORT, self.data["jobs"][4]["status"])


G5A_34 = job("G5", 34, part="a", steps=[step("1", ["408", "134"], "passed"), step("4", ["142"], "passed")])
G5B_34 = job("G5", 34, part="b", steps=[step("5", ["130"], "passed"),
                                        step("9", ["154", "156", "140"], "failed", "expected the picked valid code")],
             feasibility={"F4": {"holds": True, "evidence": "scanned"}})
PART_MATRIX = [{"group": "G1", "part": "", "api": 34, "steps": "all"},
               {"group": "G5", "part": "a", "api": 34, "steps": "1–4"},
               {"group": "G5", "part": "b", "api": 34, "steps": "5–12"},
               {"group": "G5", "part": "c", "api": 34, "steps": "13–16"}]
PART_REPORTS = {("G1", 34): G1_34, ("G5a", 34): G5A_34, ("G5b", 34): G5B_34}


class PartsTest(unittest.TestCase):

    def setUp(self):
        self.text, self.data = report.summarise(PART_MATRIX, PART_REPORTS, "success", BUILD)

    def test_one_line_per_part(self):
        rows = [ln for ln in self.text.splitlines() if ln.startswith("| G")]
        self.assertEqual(["| G1 API 34", "| G5a API 34", "| G5b API 34", "| G5c API 34"],
                         [ln.split(" | ")[0] for ln in rows])
        self.assertIn("| G5a API 34 | finished | 2 | 0 | 0 | 0 | 0 | 0 | 0 |", self.text)
        self.assertIn("| G5b API 34 | finished | 1 | 0 | 1 | 0 | 0 | 0 | 0 |", self.text)

    def test_missing_part_has_no_report(self):
        self.assertIn(f"| G5c API 34 | {report.NO_REPORT} | 0 | 0 | 0 | 0 | 0 | 0 | 0 |", self.text)

    def test_not_passed_with_the_part(self):
        self.assertIn("- G5b API 34 step 9 (154, 156, 140): failed: expected the picked valid code", self.text)
        entry = [e for e in self.data["not_passed"] if e["step"] == "9"][0]
        self.assertEqual(("G5b", "G5", "b", 34), (entry["job"], entry["group"], entry["part"], entry["api"]))
        self.assertIn("- G5b API 34: F4 holds: scanned", self.text)

    def test_data_jobs_carry_job_and_part(self):
        self.assertEqual([("G1", "G1", ""), ("G5a", "G5", "a"), ("G5b", "G5", "b"), ("G5c", "G5", "c")],
                         [(j["job"], j["group"], j["part"]) for j in self.data["jobs"]])

    def test_load_two_parts_of_one_group(self):
        with tempfile.TemporaryDirectory() as folder:
            for name, rep in (("G5a", G5A_34), ("G5b", G5B_34), ("G1", G1_34)):
                path = Path(folder, f"result-{name}-api34", "report.json")
                path.parent.mkdir()
                path.write_text(json.dumps(rep))
            loaded = report.load(folder)
        self.assertEqual({("G1", 34), ("G5a", 34), ("G5b", 34)}, set(loaded))
        self.assertEqual("5", loaded[("G5b", 34)]["steps"][0]["step"])


class WarningTest(unittest.TestCase):

    def test_build_files_differ(self):
        text, _ = report.summarise(MATRIX, REPORTS, "success",
                                   dict(BUILD, differs=["app/", "settings.gradle.kts"]))
        self.assertIn("commit `0123456`.\n\n**Warning:** the build is older than the code under test: `app/`, "
                      "`settings.gradle.kts` differ between the build's commit `0123456` and the suite's commit "
                      "`89abcde`.\n\n| Job", text)

    def test_one_build_file_differs(self):
        text, _ = report.summarise(MATRIX, REPORTS, "success", dict(BUILD, differs=["gradle.properties"]))
        self.assertIn("`gradle.properties` differs between the build's commit", text)

    def test_not_compared(self):
        text, _ = report.summarise(MATRIX, REPORTS, "success", dict(BUILD, differs="unknown"))
        self.assertIn("**Warning:** the build may be older than the code under test: the build's commit `0123456` "
                      "and the suite's commit `89abcde` could not be compared.", text)


class OtherRunsTest(unittest.TestCase):

    def test_refused_plan(self):
        build = {"id": "", "number": "", "given": "abc", "branch": "", "sha": "", "url": "", "differs": []}
        text, data = report.summarise([], {}, "failure", build)
        self.assertIn("build-apk run abc.", text)
        self.assertIn("No emulator job ran: the job plan did not succeed (failure), so it refused the start.", text)
        self.assertNotIn("| Job", text)
        self.assertEqual([], data["jobs"])

    def test_empty_matrix(self):
        text, _ = report.summarise([], {}, "success", BUILD)
        self.assertIn("No job matched the ticked groups and API levels", text)
        self.assertNotIn("| Job", text)

    def test_everything_passed(self):
        text, _ = report.summarise([{"group": "G6", "api": 34}],
                                   {("G6", 34): job("G6", 34, steps=[step("1", ["178"], "passed")])}, "success", BUILD)
        self.assertIn("### Steps that did not pass\n\nNone.", text)


class MainTest(unittest.TestCase):

    def test_reads_artifacts_and_writes_the_report(self):
        with tempfile.TemporaryDirectory() as folder:
            results = Path(folder, "results")
            for (group, api), rep in REPORTS.items():
                path = results / f"result-{group}-api{api}" / "report.json"
                path.parent.mkdir(parents=True)
                path.write_text(json.dumps(rep))
            (results / "result-G9-api37").mkdir()
            (results / "result-G9-api37" / "report.json").write_text("not json")
            summary = Path(folder, "summary")
            env = {"MATRIX": json.dumps({"include": MATRIX}), "PLAN_RESULT": "success", "BUILD_RUN": "",
                   "BUILD_ID": BUILD["id"], "BUILD_NUMBER": "164", "BUILD_BRANCH": "main", "BUILD_SHA": SHA,
                   "BUILD_DIFFERS": "app/ gradle/", "GITHUB_SHA": SUITE_SHA, "GITHUB_SERVER_URL": "https://github.com",
                   "GITHUB_REPOSITORY": "keltauth/keltkey-android", "GITHUB_STEP_SUMMARY": str(summary)}
            cwd = os.getcwd()
            os.chdir(folder)
            try:
                with contextlib.redirect_stdout(io.StringIO()) as printed:
                    code = report.main(["report.py", str(results)], env)
            finally:
                os.chdir(cwd)
            self.assertEqual(0, code)
            self.assertIn("is not a job report; skipped", printed.getvalue())
            text = summary.read_text()
            self.assertEqual(text, Path(folder, "emulator-report", "report.md").read_text())
            self.assertIn(f"build-apk run [#164]({BUILD['url']}), branch `main`, commit `0123456`.", text)
            self.assertIn("**Warning:** the build is older than the code under test: `app/`, `gradle/` differ", text)
            self.assertIn("| G6 API 37 | finished | 1 | 0 | 1 | 1 |", text)
            data = json.loads(Path(folder, "emulator-report", "report.json").read_text())
            self.assertEqual(5, len(data["jobs"]))
            self.assertEqual(dict(BUILD, given="", differs=["app/", "gradle/"]), data["build_run"])

    def test_differs_unknown(self):
        build = report.build_of({"BUILD_ID": "1", "BUILD_NUMBER": "2", "BUILD_DIFFERS": "unknown"})
        self.assertEqual("unknown", build["differs"])
        self.assertEqual([], report.build_of({"BUILD_ID": "1", "BUILD_NUMBER": "2", "BUILD_DIFFERS": ""})["differs"])

    def test_refused_plan_without_outputs(self):
        with tempfile.TemporaryDirectory() as folder:
            cwd = os.getcwd()
            os.chdir(folder)
            try:
                with contextlib.redirect_stdout(io.StringIO()):
                    code = report.main(["report.py", "results"], {"MATRIX": "", "PLAN_RESULT": "failure",
                                                                  "BUILD_RUN": "abc", "BUILD_ID": "",
                                                                  "BUILD_NUMBER": ""})
            finally:
                os.chdir(cwd)
            self.assertEqual(0, code)
            text = Path(folder, "emulator-report", "report.md").read_text()
            self.assertIn("No emulator job ran", text)
            self.assertIn("build-apk run abc.", text)


if __name__ == "__main__":
    unittest.main(verbosity=2)
