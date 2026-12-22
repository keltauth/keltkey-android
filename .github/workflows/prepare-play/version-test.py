#!/usr/bin/env python3
"""Tests .github/workflows/play-release/version.py (play-release-build T2-T5, design §14.1) with release lists, a stub
urlopen, stub git functions and a temporary git repository. Run from anywhere:
python3 .github/workflows/play-release/version-test.py
"""

import contextlib
import datetime
import importlib.util
import io
import json
import os
import shutil
import socket
import subprocess
import sys
import tempfile
import unittest
import urllib.error
from pathlib import Path

sys.dont_write_bytecode = True                  # no __pycache__ next to the scripts when run by hand
HERE = Path(__file__).resolve().parent
SPEC = importlib.util.spec_from_file_location("version", HERE / "version.py")
version = importlib.util.module_from_spec(SPEC)
SPEC.loader.exec_module(version)

API = "https://api.github.com"
REPOSITORY = "keltauth/keltkey-android"
SHA = "0123456789abcdef0123456789abcdef01234567"
START = datetime.datetime(2026, 1, 1)


def published(minutes):
    return (START + datetime.timedelta(minutes=minutes)).strftime("%Y-%m-%dT%H:%M:%SZ")


def releases(*tags):
    """Releases with ids 1, 2, … published one minute apart in the given order."""
    return [{"id": i, "tag_name": tag, "draft": False, "prerelease": False, "published_at": published(i)}
            for i, tag in enumerate(tags, start=1)]


def last_code(entries):
    """The versionCode of the last entry, counted with the entries published up to it."""
    return version.compute(entries[-1]["id"], entries[-1]["tag_name"], entries, REPOSITORY).code


class ParseTagTest(unittest.TestCase):

    def test_release_tags(self):
        for tag, code, name in [("v1.2.3", 1020300, "1.2.3"), ("v0.0.1", 100, "0.0.1"), ("v0.1.0", 10000, "0.1.0"),
                                ("v99.99.99", 99999900, "99.99.99"), ("v0.0.0", 0, "0.0.0")]:
            self.assertEqual(version.Tag("release", code, name), version.parse_tag(tag), tag)

    def test_diagnostic_tags(self):
        for tag in ["diagnostic-1", "diagnostic-123456789"]:
            self.assertEqual(version.Tag("diagnostic", None, tag), version.parse_tag(tag), tag)

    def test_other_tags(self):
        for tag in ["v1.02.3", "V1.2.3", "v1.2", "v1.2.3.4", "v100.0.0", "v1.2.3 ", "v1.2.3\n", "diagnostic-0",
                    "diagnostic-01", "diagnostic-", "diagnostic-1234567890", "diagnostic-x", "release-1"]:
            self.assertIsNone(version.parse_tag(tag), repr(tag))


class ComputeTest(unittest.TestCase):

    def test_release_tag(self):
        self.assertEqual(version.Version(1020300, "1.2.3", "off", None, None),
                         version.compute(7, "v1.2.3", None, REPOSITORY))

    def test_v0_0_0_raises(self):
        with self.assertRaises(version.VersionError) as raised:
            version.compute(7, "v0.0.0", None, REPOSITORY)
        self.assertEqual("v0.0.0 gives versionCode 0, which Android does not accept.", str(raised.exception))

    def test_example(self):
        entries = releases("v1.2.3", "diagnostic-1", "diagnostic-2", "v1.2.4", "diagnostic-3")
        codes = [last_code(entries[:i]) for i in range(1, len(entries) + 1)]
        self.assertEqual([1020300, 1020301, 1020302, 1020400, 1020401], codes)

    def test_diagnostic_values(self):
        entries = releases("v1.2.3", "diagnostic-1", "diagnostic-2")
        self.assertEqual(version.Version(1020302, "diagnostic-2", "on", "v1.2.3", 2),
                         version.compute(3, "diagnostic-2", entries, REPOSITORY))

    def test_rerun_ignores_later_releases(self):
        entries = releases("v1.2.3", "diagnostic-1", "diagnostic-2", "v1.2.4", "diagnostic-3")
        self.assertEqual(1020302, version.compute(3, "diagnostic-2", entries, REPOSITORY).code)

    def test_no_release_before(self):
        entries = releases("diagnostic-1", "diagnostic-2")
        self.assertEqual(version.Version(1, "diagnostic-1", "on", None, 1),
                         version.compute(1, "diagnostic-1", entries[:1], REPOSITORY))
        self.assertEqual(2, version.compute(2, "diagnostic-2", entries, REPOSITORY).code)

    def test_drafts_and_unpublished_ignored(self):
        entries = releases("v1.2.3", "diagnostic-1", "v1.2.4", "diagnostic-2", "diagnostic-3")
        entries[1]["draft"] = True                  # a draft diagnostic build: not counted
        entries[2]["published_at"] = None           # a release without a publish time: never the base
        del entries[3]["published_at"]
        self.assertEqual(1020301, last_code(entries))

    def test_prerelease_counts(self):
        entries = releases("v1.2.3", "diagnostic-1", "v1.2.4", "diagnostic-2")
        entries[1]["prerelease"] = True
        entries[2]["prerelease"] = True
        self.assertEqual(1020401, last_code(entries))
        self.assertEqual(1020301, last_code(entries[:2]))

    def test_other_tag_forms_count_for_nothing(self):
        entries = releases("v1.2.3", "diagnostic-1", "v1.3", "release-2", "diagnostic-01", "diagnostic-2")
        self.assertEqual(version.Version(1020302, "diagnostic-2", "on", "v1.2.3", 2),
                         version.compute(6, "diagnostic-2", entries, REPOSITORY))

    def test_ties_ordered_by_id(self):
        entries = releases("v1.2.3", "diagnostic-1", "diagnostic-2")
        entries[1]["published_at"] = entries[2]["published_at"]
        entries[1]["id"], entries[2]["id"] = 30, 20       # diagnostic-2 has the lower id, so it comes first
        listed = [entries[0], entries[1], entries[2]]
        self.assertEqual(1020301, version.compute(20, "diagnostic-2", listed, REPOSITORY).code)
        self.assertEqual(1020302, version.compute(30, "diagnostic-1", listed, REPOSITORY).code)

    def test_99_fit_and_the_100th_raises(self):
        entries = releases("v1.2.3", *(f"diagnostic-{i}" for i in range(1, 101)))
        self.assertEqual(1020399, last_code(entries[:100]))
        with self.assertRaises(version.VersionError) as raised:
            last_code(entries)
        self.assertEqual("diagnostic-100 would be diagnostic build 100 after v1.2.3; at most 99 fit before the next "
                         "release. Publish a release vX.Y.Z first.", str(raised.exception))

    def test_the_100th_before_the_first_release_raises(self):
        entries = releases(*(f"diagnostic-{i}" for i in range(1, 101)))
        self.assertEqual(99, last_code(entries[:99]))
        with self.assertRaises(version.VersionError) as raised:
            last_code(entries)
        self.assertEqual("diagnostic-100 would be diagnostic build 100 before the first release; at most 99 fit "
                         "before the next release. Publish a release vX.Y.Z first.", str(raised.exception))

    def test_lower_version_after_higher(self):
        self.assertEqual(1020401, last_code(releases("v9.0.0", "v1.2.4", "diagnostic-1")))

    def test_failed_release_still_counts(self):
        # A list holds no run results: the release v1.2.4 is the base whether or not its own run passed.
        self.assertEqual(1020401, last_code(releases("v1.2.3", "diagnostic-1", "v1.2.4", "diagnostic-2")))

    def test_base_release_v0_0_0(self):
        self.assertEqual(1, last_code(releases("v0.0.0", "diagnostic-1")))

    def test_own_release_missing_raises(self):
        entries = releases("v1.2.3", "diagnostic-1")
        entries[1]["draft"] = True
        with self.assertRaises(version.VersionError) as raised:
            version.compute(2, "diagnostic-1", entries, REPOSITORY)
        self.assertEqual("Release 2 (diagnostic-1) is not among the published releases of keltauth/keltkey-android. "
                         "If it was published just now, re-run the job; otherwise it was deleted or turned back into "
                         "a draft (TECHNICAL.md, Release procedure (Google Play)).", str(raised.exception))

    def test_malformed_published_at_raises(self):
        entries = releases("v1.2.3", "diagnostic-1")
        entries[0]["published_at"] = "2026-01-01 00:00:00"
        with self.assertRaises(version.VersionError) as raised:
            last_code(entries)
        self.assertEqual("Release 1 has a publish time in an unknown format: 2026-01-01 00:00:00.",
                         str(raised.exception))


class OnMainTest(unittest.TestCase):

    @classmethod
    def setUpClass(cls):
        cls.root = Path(tempfile.mkdtemp())
        cls.work = cls.root / "work"
        cls.env = dict(os.environ, GIT_CONFIG_GLOBAL=os.devnull, GIT_CONFIG_SYSTEM=os.devnull)
        cls.run_git(cls.root, "-c", "init.defaultBranch=main", "init", "-q", str(cls.work))
        cls.run_git(cls.root, "init", "-q", "--bare", str(cls.root / "bare.git"))
        cls.commit("one")
        cls.ancestor = cls.head()
        cls.commit("two")
        cls.tip = cls.head()
        cls.run_git(cls.work, "checkout", "-q", "-b", "other")
        cls.commit("three")
        cls.other = cls.head()
        cls.run_git(cls.work, "remote", "add", "origin", str(cls.root / "bare.git"))
        cls.run_git(cls.work, "push", "-q", "origin", "main")
        cls.run_git(cls.work, "fetch", "-q", "origin")

    @classmethod
    def tearDownClass(cls):
        shutil.rmtree(cls.root)

    @classmethod
    def run_git(cls, cwd, *args):
        return subprocess.run(["git", *args], cwd=cwd, env=cls.env, check=True, capture_output=True, text=True)

    @classmethod
    def commit(cls, message):
        cls.run_git(cls.work, "-c", "user.name=t", "-c", "user.email=t@example.invalid", "commit", "-q",
                    "--allow-empty", "-m", message)

    @classmethod
    def head(cls):
        return cls.run_git(cls.work, "rev-parse", "HEAD").stdout.strip()

    def git(self, *args):
        return subprocess.run(["git", *args], cwd=self.work, env=self.env, capture_output=True, text=True)

    def test_tip_and_ancestor_are_on_main(self):
        self.assertTrue(version.on_main(self.tip, self.git))
        self.assertTrue(version.on_main(self.ancestor, self.git))

    def test_other_branch_is_not_on_main(self):
        self.assertFalse(version.on_main(self.other, self.git))

    def test_unknown_sha_raises(self):
        with self.assertRaises(version.VersionError) as raised:
            version.on_main("f" * 40, self.git)
        self.assertRegex(str(raised.exception), r"^Could not check whether fffffff is on main: \S")
        self.assertNotIn("\n", str(raised.exception))


class Response:
    def __init__(self, body, link=None, status=200):
        self.status = status
        self.headers = {"Link": link} if link else {}
        self.body = body if isinstance(body, bytes) else json.dumps(body).encode()

    def __enter__(self):
        return self

    def __exit__(self, *exc):
        return False

    def read(self):
        return self.body


class Urlopen:
    """Records every request; answers with the next of the given answers (a Response or an exception)."""

    def __init__(self, *answers, repeat=False):
        self.answers = list(answers)
        self.repeat = repeat
        self.requests = []

    def __call__(self, request, timeout=None):
        self.requests.append((request, timeout))
        answer = self.answers[0] if self.repeat else self.answers.pop(0)
        if isinstance(answer, Exception):
            raise answer
        return answer


def page_url(page):
    return f"{API}/repos/{REPOSITORY}/releases?per_page=100&page={page}"


class ListReleasesTest(unittest.TestCase):

    def fails(self, urlopen, message):
        with self.assertRaises(version.VersionError) as raised:
            version.list_releases(API, REPOSITORY, "token-x", urlopen)
        self.assertEqual(f"Could not list the releases of {REPOSITORY}: {message}", str(raised.exception))

    def test_two_pages_joined(self):
        first, second = releases("v1.2.3", "diagnostic-1"), releases("diagnostic-2")
        urlopen = Urlopen(Response(first, link=f'<{page_url(2)}>; rel="next", <{page_url(2)}>; rel="last"'),
                          Response(second, link=f'<{page_url(1)}>; rel="prev", <{page_url(1)}>; rel="first"'))
        self.assertEqual(first + second, version.list_releases(API, REPOSITORY, "token-x", urlopen))
        (request, timeout), (request2, _) = urlopen.requests
        self.assertEqual(f"{API}/repos/{REPOSITORY}/releases?per_page=100", request.full_url)
        self.assertEqual(page_url(2), request2.full_url)
        self.assertEqual(30, timeout)
        self.assertEqual({"Accept": "application/vnd.github+json", "Authorization": "Bearer token-x",
                          "X-github-api-version": "2022-11-28", "User-agent": "keltkey-play-release"},
                         dict(request.header_items()))

    def test_next_page_off_host_raises_without_request(self):
        urlopen = Urlopen(Response([], link='<https://example.com/releases?page=2>; rel="next"'))
        self.fails(urlopen, f"the next page is not on {API}.")
        self.assertEqual(1, len(urlopen.requests))
        urlopen = Urlopen(Response([], link='<https://api.github.com.example.com/releases?page=2>; rel="next"'))
        self.fails(urlopen, f"the next page is not on {API}.")
        self.assertEqual(1, len(urlopen.requests))

    def test_http_500(self):
        self.fails(Urlopen(urllib.error.HTTPError(page_url(1), 500, "Internal Server Error", {}, None)), "HTTP 500.")

    def test_status_other_than_200(self):
        self.fails(Urlopen(Response([], status=203)), "HTTP 203.")

    def test_timeout(self):
        self.fails(Urlopen(socket.timeout("timed out")), "timed out.")
        self.fails(Urlopen(urllib.error.URLError(socket.timeout("timed out"))), "timed out.")

    def test_network_error(self):
        self.fails(Urlopen(urllib.error.URLError("Name or service not known")), "Name or service not known.")

    def test_not_a_list(self):
        self.fails(Urlopen(Response({"message": "Not Found"})), "the answer is not a list.")
        self.fails(Urlopen(Response(b"<html>")), "the answer is not a list.")

    def test_101st_page_raises_without_request(self):
        urlopen = Urlopen(Response([], link=f'<{page_url(2)}>; rel="next"'), repeat=True)
        self.fails(urlopen, "more than 100 pages.")
        self.assertEqual(100, len(urlopen.requests))


def no_git(*args):
    raise AssertionError(f"git {args} was called")


def git_exit(code, stderr=""):
    return lambda *args: subprocess.CompletedProcess(["git", *args], code, "", stderr)


class MainTest(unittest.TestCase):

    def setUp(self):
        self.root = Path(tempfile.mkdtemp())
        self.output = self.root / "output"
        self.summary = self.root / "summary"
        self.output.write_text("", encoding="utf-8")
        self.summary.write_text("", encoding="utf-8")

    def tearDown(self):
        shutil.rmtree(self.root)

    def run_main(self, payload, urlopen=None, git=no_git):
        event = self.root / "event.json"
        event.write_text(json.dumps(payload), encoding="utf-8")
        env = {"GITHUB_EVENT_PATH": str(event), "GITHUB_SHA": SHA, "GITHUB_API_URL": API,
               "GITHUB_REPOSITORY": REPOSITORY, "GITHUB_TOKEN": "token-x", "GITHUB_OUTPUT": str(self.output),
               "GITHUB_STEP_SUMMARY": str(self.summary)}
        out, err = io.StringIO(), io.StringIO()
        with contextlib.redirect_stdout(out), contextlib.redirect_stderr(err):
            status = version.main(env, urlopen or Urlopen(), git)
        return status, out.getvalue(), err.getvalue()

    def assertFailed(self, result, message):
        status, out, _ = result
        self.assertEqual(1, status)
        self.assertEqual("::error::" + message + "\n", out)
        self.assertEqual("", self.output.read_text(encoding="utf-8"))

    def test_release(self):
        status, out, _ = self.run_main({"release": {"id": 5, "tag_name": "v1.2.3"}}, git=git_exit(0))
        self.assertEqual((0, ""), (status, out))
        self.assertEqual("version-code=1020300\nversion-name=1.2.3\nlogging=off\n",
                         self.output.read_text(encoding="utf-8"))
        self.assertEqual("### Version of v1.2.3\n| | |\n|---|---|\n| Kind | release from main |\n"
                         "| Commit | `0123456` |\n| versionName | `1.2.3` |\n| versionCode | 1020300 |\n"
                         "| LOGGING | off |\n", self.summary.read_text(encoding="utf-8"))

    def test_release_checks_the_tagged_commit(self):
        calls = []

        def git(*args):
            calls.append(args)
            return subprocess.CompletedProcess(["git", *args], 0, "", "")
        self.run_main({"release": {"id": 5, "tag_name": "v1.2.3"}}, git=git)
        self.assertEqual([("merge-base", "--is-ancestor", SHA, "refs/remotes/origin/main")], calls)

    def test_diagnostic(self):
        urlopen = Urlopen(Response(releases("v1.2.3", "diagnostic-1", "diagnostic-2", "v1.2.4")))
        status, out, _ = self.run_main({"release": {"id": 3, "tag_name": "diagnostic-2"}}, urlopen=urlopen)
        self.assertEqual((0, ""), (status, out))
        self.assertEqual("version-code=1020302\nversion-name=diagnostic-2\nlogging=on\n",
                         self.output.read_text(encoding="utf-8"))
        self.assertEqual("### Version of diagnostic-2\n| | |\n|---|---|\n| Kind | diagnostic build |\n"
                         "| Commit | `0123456` |\n| versionName | `diagnostic-2` |\n| versionCode | 1020302 |\n"
                         "| LOGGING | on |\n| Base release | `v1.2.3` (1020300) |\n"
                         "| Diagnostic build after it | 2 of at most 99 |\n", self.summary.read_text(encoding="utf-8"))

    def test_diagnostic_without_base(self):
        urlopen = Urlopen(Response(releases("diagnostic-1")))
        status, _, _ = self.run_main({"release": {"id": 1, "tag_name": "diagnostic-1"}}, urlopen=urlopen)
        self.assertEqual(0, status)
        self.assertIn("| Base release | none (0) |\n| Diagnostic build after it | 1 of at most 99 |\n",
                      self.summary.read_text(encoding="utf-8"))

    def test_not_on_main(self):
        self.assertFailed(self.run_main({"release": {"id": 5, "tag_name": "v1.2.3"}}, git=git_exit(1)),
                          "v1.2.3 points to 0123456, which is not on main. A release tag must be on main; publish a "
                          "new release with a new tag on main (TECHNICAL.md, Release procedure (Google Play)).")

    def test_git_fails(self):
        self.assertFailed(self.run_main({"release": {"id": 5, "tag_name": "v1.2.3"}},
                                        git=git_exit(128, "fatal: bad object\nmore\n")),
                          "Could not check whether 0123456 is on main: fatal: bad object")

    def test_unknown_tag(self):
        self.assertFailed(self.run_main({"release": {"id": 5, "tag_name": "v1.2"}}),
                          "v1.2 is not a release tag vX.Y.Z (each part 0 to 99, without leading zeros) or a "
                          "diagnostic tag diagnostic-N (N from 1, without leading zeros). See TECHNICAL.md, Release "
                          "procedure (Google Play).")

    def test_message_with_newline_is_escaped(self):
        status, out, _ = self.run_main({"release": {"id": 5, "tag_name": "x\n::warning::y 100%\r"}})
        self.assertEqual(1, status)
        self.assertEqual(1, len(out.splitlines()))
        self.assertTrue(out.startswith("::error::x%0A::warning::y 100%25%0D is not a release tag"), out)
        self.assertEqual("", self.output.read_text(encoding="utf-8"))

    def test_releases_api_failure(self):
        urlopen = Urlopen(urllib.error.HTTPError(page_url(1), 502, "Bad Gateway", {}, None))
        self.assertFailed(self.run_main({"release": {"id": 1, "tag_name": "diagnostic-1"}}, urlopen=urlopen),
                          f"Could not list the releases of {REPOSITORY}: HTTP 502.")

    def test_unexpected_payload(self):
        status, out, err = self.run_main({"release": {"id": "5", "tag_name": "v1.2.3"}})
        self.assertEqual(1, status)
        self.assertTrue(out.startswith("::error::The version script failed: "), out)
        self.assertEqual(1, len(out.splitlines()))
        self.assertIn("Traceback", err)
        self.assertEqual("", self.output.read_text(encoding="utf-8"))
        status, out, _ = self.run_main({"action": "published"})
        self.assertEqual((1, "::error::The version script failed: 'release'\n"), (status, out))


if __name__ == "__main__":
    unittest.main()
