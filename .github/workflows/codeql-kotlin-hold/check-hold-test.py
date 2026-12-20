#!/usr/bin/env python3
"""Tests .github/workflows/codeql-kotlin-hold/check-hold.py (codeql-kotlin-hold M2, M3, T1-T4) with temporary
repository files and a stub `gh api`; the real dependabot.yml and codeql.yml are checked too. Run from anywhere:
python3 .github/workflows/codeql-kotlin-hold/check-hold-test.py
"""

import contextlib
import importlib.util
import io
import json
import os
import sys
import tempfile
import unittest
import unittest.mock
from pathlib import Path

sys.dont_write_bytecode = True
HERE = Path(__file__).resolve().parent
ROOT = HERE.parents[2]
SPEC = importlib.util.spec_from_file_location("check_hold", HERE / "check-hold.py")
check = importlib.util.module_from_spec(SPEC)
SPEC.loader.exec_module(check)

REPOSITORY = "keltauth/keltkey-android"
SHA = "819595899d1cfe1cc8699600736abce75d59edb3"
HOLD = """\
    ignore:
      - dependency-name: org.jetbrains.kotlin.plugin.compose
        versions: [">= 2.5.0"]
"""
CODEQL = f"""\
      - uses: github/codeql-action/init@{SHA} # v4
      - uses: github/codeql-action/analyze@{SHA} # v4
"""
VERSIONS_24 = 'VERSIONS = [\n    "1.8.0",\n    "2.4.0",\n    "2.4.20",\n]\n\ndef f():\n    return "9.9.9"\n'
VERSIONS_25 = 'VERSIONS = [\n    "2.4.20",\n    "2.5.0-Beta1",\n]\n'


class Stub:
    """Answers `gh api` calls from a dict of endpoint -> text; records every call."""

    def __init__(self, cli="2.27.6", versions=VERSIONS_24, issues=None, fail=None):
        self.calls = []
        self.answers = {
            f"repos/github/codeql-action/contents/src/defaults.json?ref={SHA}": json.dumps({"cliVersion": cli}),
            f"repos/github/codeql/contents/java/kotlin-extractor/versions.bzl?ref=codeql-cli/v{cli}": versions,
            f"repos/{REPOSITORY}/issues?state=open&per_page=100": json.dumps([issues or []]),
            f"repos/{REPOSITORY}/issues": "https://github.com/keltauth/keltkey-android/issues/99\n",
        }
        self.fail = fail

    def __call__(self, *args):
        self.calls.append(args)
        endpoint = next(arg for arg in args if arg.startswith("repos/"))
        if endpoint == self.fail:
            raise check.CheckError(f"gh api {endpoint} failed: HTTP 502")
        return self.answers[endpoint]


class CheckHoldTest(unittest.TestCase):
    def setUp(self):
        self.tmp = tempfile.TemporaryDirectory()
        self.root = Path(self.tmp.name)
        (self.root / ".github/workflows").mkdir(parents=True)
        self.write(HOLD, CODEQL)
        self.summary = self.root / "summary.md"
        patcher = unittest.mock.patch.dict(os.environ, {"GITHUB_STEP_SUMMARY": str(self.summary)})
        patcher.start()
        self.addCleanup(patcher.stop)
        self.addCleanup(self.tmp.cleanup)

    def write(self, dependabot, codeql):
        (self.root / ".github/dependabot.yml").write_text("version: 2\nupdates:\n" + dependabot, encoding="utf-8")
        (self.root / ".github/workflows/codeql.yml").write_text(codeql, encoding="utf-8")

    def run_check(self, stub):
        out = io.StringIO()
        with contextlib.redirect_stdout(out):
            url = check.run(self.root, REPOSITORY, stub)
        return url, out.getvalue()

    def posts(self, stub):
        return [call for call in stub.calls if "POST" in call]

    def test_not_supported_yet(self):
        stub = Stub()
        url, out = self.run_check(stub)
        self.assertIsNone(url)
        self.assertIn("::notice::CodeQL CLI 2.27.6 (codeql-action 819595899d1c) supports Kotlin up to 2.4.20", out)
        self.assertEqual(self.posts(stub), [])
        self.assertIn("the hold of Kotlin 2.5.0 and later stays", self.summary.read_text())

    def test_supported_opens_one_issue(self):
        stub = Stub(cli="2.28.0", versions=VERSIONS_25)
        url, out = self.run_check(stub)
        self.assertEqual(url, "https://github.com/keltauth/keltkey-android/issues/99")
        (post,) = self.posts(stub)
        self.assertIn("title=CodeQL supports Kotlin 2.5.0: lift the Dependabot hold", post)
        body = next(arg for arg in post if arg.startswith("body="))
        self.assertIn("CodeQL CLI 2.28.0", body)
        self.assertIn(SHA, body)
        self.assertIn('`versions: [">= 2.5.0"]`', body)
        self.assertIn("Remove the workflow `.github/workflows/codeql-kotlin-hold.yml`", body)
        self.assertIn("::warning::CodeQL CLI 2.28.0 supports Kotlin 2.5.0-Beta1: the hold can be lifted. Opened", out)

    def test_supported_issue_already_open(self):
        issues = [
            {"title": "CodeQL supports Kotlin 2.5.0: lift the Dependabot hold", "html_url": "u-pr", "pull_request": {}},
            {"title": "CodeQL supports Kotlin 2.5.0: lift the Dependabot hold", "html_url": "u-issue"},
        ]
        stub = Stub(cli="2.28.0", versions=VERSIONS_25, issues=issues)
        url, out = self.run_check(stub)
        self.assertEqual(url, "u-issue")
        self.assertEqual(self.posts(stub), [])
        self.assertIn("The issue is open: u-issue", out)

    def test_no_hold_does_nothing(self):
        self.write("  - package-ecosystem: gradle\n", CODEQL)
        stub = Stub()
        url, out = self.run_check(stub)
        self.assertIsNone(url)
        self.assertEqual(stub.calls, [])
        self.assertIn("::notice::No Kotlin hold", out)

    def test_pin_is_read_at_run_time(self):
        """A changed pin in codeql.yml (a merged Dependabot update) is the commit whose CLI version is read (M3)."""
        new_sha = "b" * 40
        self.write(HOLD, CODEQL.replace(SHA, new_sha))
        stub = Stub()
        stub.answers[f"repos/github/codeql-action/contents/src/defaults.json?ref={new_sha}"] = json.dumps(
            {"cliVersion": "2.28.0"})
        stub.answers["repos/github/codeql/contents/java/kotlin-extractor/versions.bzl?ref=codeql-cli/v2.28.0"] = VERSIONS_25
        url, _ = self.run_check(stub)
        self.assertIsNotNone(url)
        self.assertNotIn(f"repos/github/codeql-action/contents/src/defaults.json?ref={SHA}",
                         [arg for call in stub.calls for arg in call])

    def test_two_pinned_commits_fail(self):
        self.write(HOLD, CODEQL + "      - uses: github/codeql-action/init@" + "a" * 40 + "\n")
        with self.assertRaisesRegex(check.CheckError, "2 different codeql-action commits"):
            self.run_check(Stub())

    def test_malformed_inputs_fail(self):
        with self.assertRaisesRegex(check.CheckError, "no cliVersion"):
            check.read_cli_version("{}")
        with self.assertRaisesRegex(check.CheckError, "malformed cliVersion"):
            check.read_cli_version('{"cliVersion": "2.28"}')
        with self.assertRaisesRegex(check.CheckError, "lists no Kotlin version"):
            check.read_kotlin_versions("VERSIONS = []\n")

    def test_gh_failure_propagates(self):
        stub = Stub(fail=f"repos/github/codeql-action/contents/src/defaults.json?ref={SHA}")
        with self.assertRaisesRegex(check.CheckError, "HTTP 502"):
            self.run_check(stub)

    def test_version_order_ignores_tag(self):
        self.assertEqual(check.version_tuple("2.5.0-Beta1"), (2, 5, 0))
        self.assertLess(check.version_tuple("2.4.20"), check.version_tuple("2.5.0"))
        self.assertLess(check.version_tuple("2.4.30"), check.version_tuple("2.5.0"))

    def test_main_reports_errors(self):
        out = io.StringIO()
        with unittest.mock.patch.dict(os.environ, {"GITHUB_REPOSITORY": ""}), contextlib.redirect_stdout(out):
            self.assertEqual(check.main(), 1)
        self.assertIn("::error::GITHUB_REPOSITORY is not set.", out.getvalue())

    def test_repository_files(self):
        """A rule for the plugin in the real dependabot.yml is in the form the check reads; codeql.yml pins one
        codeql-action commit."""
        dependabot = (ROOT / ".github/dependabot.yml").read_text(encoding="utf-8")
        if f"dependency-name: {check.DEPENDENCY}" in dependabot:
            self.assertIsNotNone(check.read_hold(dependabot))
        check.read_pinned_sha((ROOT / ".github/workflows/codeql.yml").read_text(encoding="utf-8"))


if __name__ == "__main__":
    unittest.main(verbosity=2)
