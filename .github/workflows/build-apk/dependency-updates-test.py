#!/usr/bin/env python3
"""Tests .github/workflows/build-apk/dependency-updates.py (build-warnings M16, T6, design §6) with temporary files.
Run from anywhere: python3 .github/workflows/build-apk/dependency-updates-test.py
"""

import contextlib
import importlib.util
import io
import json
import sys
import tempfile
import unittest
from pathlib import Path

sys.dont_write_bytecode = True                  # no __pycache__ next to the scripts when run by hand
HERE = Path(__file__).resolve().parent
SPEC = importlib.util.spec_from_file_location("dependency_updates", HERE / "dependency-updates.py")
updates = importlib.util.module_from_spec(SPEC)
SPEC.loader.exec_module(updates)

CATALOG = "gradle/libs.versions.toml"


def result(rule, message, uri=CATALOG, line=9):
    """One SARIF result as lint writes it; uri or line None leaves the location out."""
    r = {"ruleId": rule, "level": "note", "message": {"text": message}}
    if uri is not None or line is not None:
        physical = {}
        if uri is not None:
            physical["artifactLocation"] = {"uri": uri}
        if line is not None:
            physical["region"] = {"startLine": line}
        r["locations"] = [{"physicalLocation": physical}]
    return r


def newer(package, old, new, **kw):
    return result("GradleDependency", f"A newer version of {package} than {old} is available: {new}", **kw)


def sarif(*results):
    return {"version": "2.1.0", "runs": [{"tool": {"driver": {"name": "Android Lint"}}, "results": list(results)}]}


class DependencyUpdatesTest(unittest.TestCase):
    def setUp(self):
        self.tmp = tempfile.TemporaryDirectory()
        self.addCleanup(self.tmp.cleanup)
        self.dir = Path(self.tmp.name)
        self.summary = self.dir / "summary.md"

    def run_script(self, report=None, text=None, args=True, summary=True):
        """Runs main on a report object or raw text; returns (exit code, standard output, summary text)."""
        path = self.dir / "lint.sarif"
        if report is not None:
            path.write_text(json.dumps(report), encoding="utf-8")
        if text is not None:
            path.write_text(text, encoding="utf-8")
        argv = ["dependency-updates.py"] + ([str(path)] if args else [])
        environ = {"GITHUB_STEP_SUMMARY": str(self.summary)} if summary else {}
        out = io.StringIO()
        with contextlib.redirect_stderr(io.StringIO()):
            code = updates.main(argv, environ, out)
        written = self.summary.read_text(encoding="utf-8") if self.summary.exists() else ""
        return code, out.getvalue(), written

    def test_findings_of_both_rules_give_a_table_and_notices(self):
        code, out, summary = self.run_script(sarif(
            newer("androidx.activity:activity-compose", "1.13.0", "1.13.1", line=9),
            result("NewerVersionAvailable", "A newer version of org.example:lib than 1.0 is available: 2.0", line=3)))
        self.assertEqual(0, code)
        self.assertIn("### Newer dependency versions\n", summary)
        self.assertIn("| Package | In use | Available |\n", summary)
        self.assertIn("| `androidx.activity:activity-compose` | 1.13.0 | 1.13.1 |\n", summary)
        self.assertIn("| `org.example:lib` | 1.0 | 2.0 |\n", summary)
        self.assertIn("Dependabot proposes these updates.\n", summary)
        self.assertEqual(
            ["::notice file=gradle/libs.versions.toml,line=9,title=Newer version::androidx.activity:activity-compose 1.13.0 → 1.13.1",
             "::notice file=gradle/libs.versions.toml,line=3,title=Newer version::org.example:lib 1.0 → 2.0"],
            out.splitlines())

    def test_no_finding_gives_one_line(self):
        code, out, summary = self.run_script(sarif())
        self.assertEqual((0, "", "Newer dependency versions: none reported by lint.\n"), (code, out, summary))

    def test_other_rules_are_skipped(self):
        code, out, summary = self.run_script(sarif(result("UnusedResources", "The resource R.color.x appears to be unused")))
        self.assertEqual((0, "", "Newer dependency versions: none reported by lint.\n"), (code, out, summary))

    def test_a_missing_file_gives_its_line(self):
        code, out, summary = self.run_script()
        self.assertEqual((0, "", "Newer dependency versions: no lint report was written.\n"), (code, out, summary))

    def test_an_invalid_json_gives_a_warning_and_its_line(self):
        code, out, summary = self.run_script(text="{not json")
        self.assertEqual(0, code)
        self.assertTrue(out.startswith("::warning::The lint report "), out)
        self.assertIn("cannot be read", out)
        self.assertEqual("Newer dependency versions: the lint report cannot be read.\n", summary)

    def test_a_wrong_shape_gives_a_warning_and_its_line(self):
        for text in ('[]', '{"runs": 5}', '{"runs": [3]}', '{"runs": [{"results": {}}]}', '{"runs": [{"results": [1]}]}'):
            with self.subTest(text=text):
                self.summary.unlink(missing_ok=True)
                code, out, summary = self.run_script(text=text)
                self.assertEqual(0, code)
                self.assertTrue(out.startswith("::warning::"), out)
                self.assertEqual("Newer dependency versions: the lint report cannot be read.\n", summary)

    def test_a_report_over_16_mib_cannot_be_read(self):
        path = self.dir / "lint.sarif"
        with open(path, "wb") as f:
            f.truncate(updates.MAX_BYTES + 1)
        code, out, summary = self.run_script()
        self.assertEqual(0, code)
        self.assertIn("16 MiB", out)
        self.assertEqual("Newer dependency versions: the lint report cannot be read.\n", summary)

    def test_a_message_that_does_not_match_is_a_row_with_question_marks(self):
        code, out, summary = self.run_script(sarif(result("GradleDependency", "Something else", line=4)))
        self.assertEqual(0, code)
        self.assertIn("| `Something else` | ? | ? |\n", summary)
        self.assertIn("title=Newer version::Something else ? → ?", out)

    def test_cells_and_notices_are_escaped(self):
        message = "A newer version of a|b`c than 1 is available: 2"
        _, _, summary = self.run_script(sarif(result("GradleDependency", message)))
        self.assertIn("| `a\\|bc` | 1 | 2 |\n", summary)
        for text, expected in (("100%", "100%25"), ("a\nb", "a%0Ab"), ("a\rb", "a%0Db")):
            self.assertEqual(expected, updates.escape_data(text))
        self.assertEqual("a%3Ab%2Cc%25", updates.escape_property("a:b,c%"))
        _, out, _ = self.run_script(sarif(result("GradleDependency", "50%\nsure, ok")))
        self.assertIn("::50%25%0Asure, ok ? → ?", out)

    def test_a_file_with_a_colon_or_comma_is_escaped_in_the_property(self):
        _, out, _ = self.run_script(sarif(newer("a:b", "1", "2", uri="dir/a,b.toml", line=2)))
        self.assertIn("::notice file=dir/a%2Cb.toml,line=2,title=", out)

    def test_an_unusable_location_gives_a_notice_without_file_and_line(self):
        for uri, line in (("/abs/libs.versions.toml", 9), ("../libs.versions.toml", 9), ("a/../b.toml", 9),
                          ("file:///x/libs.versions.toml", 9), (CATALOG, 0), (CATALOG, "9"), (CATALOG, True),
                          (None, 9), (CATALOG, None), (None, None)):
            with self.subTest(uri=uri, line=line):
                _, out, summary = self.run_script(sarif(newer("a:b", "1", "2", uri=uri, line=line)))
                self.assertEqual("::notice title=Newer version::a:b 1 → 2\n", out)
                self.assertIn("| `a:b` | 1 | 2 |\n", summary)

    def test_a_missing_argument_exits_2(self):
        code, out, summary = self.run_script(sarif(), args=False)
        self.assertEqual((2, "", ""), (code, out, summary))

    def test_a_missing_step_summary_exits_2(self):
        code, out, summary = self.run_script(sarif(newer("a:b", "1", "2")), summary=False)
        self.assertEqual((2, "", ""), (code, out, summary))

    def test_the_real_report_shape_of_this_specs_run(self):
        report = sarif(
            result("NewerVersionAvailable",
                   "A newer version of org.jetbrains.kotlin.plugin.compose than 2.4.21 is available: 2.5.0", line=3),
            newer("androidx.activity:activity-compose", "1.13.0", "1.13.1", line=9),
            newer("androidx.lifecycle:lifecycle-runtime-compose", "2.11.0", "2.11.1", line=11),
            newer("androidx.lifecycle:lifecycle-viewmodel-compose", "2.11.0", "2.11.1", line=11))
        code, out, summary = self.run_script(report)
        self.assertEqual(0, code)
        self.assertEqual(4, len(out.splitlines()))
        self.assertIn("| `androidx.lifecycle:lifecycle-viewmodel-compose` | 2.11.0 | 2.11.1 |\n", summary)
        self.assertIn("file=gradle/libs.versions.toml,line=11,", out)

    def test_the_summary_is_appended(self):
        self.summary.write_text("earlier\n", encoding="utf-8")
        _, _, summary = self.run_script(sarif())
        self.assertTrue(summary.startswith("earlier\n"))


if __name__ == "__main__":
    unittest.main()
