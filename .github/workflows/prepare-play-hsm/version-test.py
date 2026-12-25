#!/usr/bin/env python3
"""Tests .github/workflows/prepare-play-hsm/version.py (prepare-play M2, M5, M7, M9-M14, T2-T6, design §12.1;
cloud-hsm-signing M22, M23, T2, design §12.1) with a stub urlopen that records every request. Run from anywhere:
python3 .github/workflows/prepare-play-hsm/version-test.py
"""

import contextlib
import importlib.util
import io
import json
import socket
import sys
import tempfile
import unittest
import urllib.error
import urllib.parse
from pathlib import Path

sys.dont_write_bytecode = True                  # no __pycache__ next to the scripts when run by hand
HERE = Path(__file__).resolve().parent
SPEC = importlib.util.spec_from_file_location("version", HERE / "version.py")
version = importlib.util.module_from_spec(SPEC)
SPEC.loader.exec_module(version)

API = "https://api.github.com"
SERVER = "https://github.com"
REPOSITORY = "keltauth/keltkey-android"
SHA = "0123456789abcdef0123456789abcdef01234567"
TOKEN = "ghs_secret_token_value"
RUN_ID = "424242"
CREATED = "2027-01-05T23:59:59Z"
RUN_URL = f"{API}/repos/{REPOSITORY}/actions/runs/{RUN_ID}"
RUNS_URL = f"{API}/repos/{REPOSITORY}/actions/workflows/prepare-play.yml/runs?per_page=1"
OLD_RUN = 712                                   # the latest run of prepare-play.yml, below BASE
BASE = "1000"


class Response:
    def __init__(self, status, body):
        self.status, self.body = status, body

    def __enter__(self):
        return self

    def __exit__(self, *args):
        return False

    def read(self):
        return self.body if isinstance(self.body, bytes) else self.body.encode("utf-8")


class Stub:
    """urlopen: answers per URL with a status and a body, an exception, or a callable; records each request."""

    def __init__(self, answers=None):
        self.answers = answers or {}
        self.requests = []
        self.timeouts = []

    def __call__(self, request, timeout=None):
        self.requests.append(request)
        self.timeouts.append(timeout)
        answer = self.answers.get(request.full_url, (404, "{}"))
        if isinstance(answer, BaseException):
            raise answer
        status, body = answer
        if status == 200:
            return Response(200, body)
        raise urllib.error.HTTPError(request.full_url, status, "error", {}, io.BytesIO(body.encode("utf-8")))

    def urls(self):
        return [request.full_url for request in self.requests]


def tag_url(tag):
    return f"{API}/repos/{REPOSITORY}/git/ref/tags/{tag}"


def run_answer(created_at=CREATED):
    return 200, json.dumps({"id": int(RUN_ID), "created_at": created_at})


def runs_answer(*numbers):
    """The answer listing prepare-play.yml's runs, newest first."""
    runs = [{"id": 900 + number, "run_number": number} for number in numbers]
    return 200, json.dumps({"total_count": len(runs), "workflow_runs": runs})


def reached(old_run, base):
    return (f"prepare-play.yml has reached run #{old_run}, which is not below PLAY_UPLOAD_HSM_RUN_BASE {base}, so the "
            f"versions of the two workflows could repeat. Set PLAY_UPLOAD_HSM_RUN_BASE above {old_run} (with room for "
            f"the changeover). See TECHNICAL.md, Changeover.")


def env_for(tmp, ref="refs/heads/main", run_number="7", code_offset=None, run_offset=None, run_base=None):
    env = {"GITHUB_REF": ref, "GITHUB_RUN_NUMBER": run_number, "GITHUB_RUN_ID": RUN_ID, "GITHUB_API_URL": API,
           "GITHUB_SERVER_URL": SERVER, "GITHUB_REPOSITORY": REPOSITORY, "GITHUB_SHA": SHA, "GITHUB_TOKEN": TOKEN,
           "GITHUB_OUTPUT": str(Path(tmp) / "output"), "GITHUB_STEP_SUMMARY": str(Path(tmp) / "summary")}
    if code_offset is not None:
        env["PLAY_VERSION_CODE_OFFSET"] = code_offset
    if run_offset is not None:
        env["VERSION_RUN_OFFSET"] = run_offset
    if run_base is not None:
        env["PLAY_UPLOAD_HSM_RUN_BASE"] = run_base
    return env


def run_main(env, stub):
    """(exit code, stdout, stderr, GITHUB_OUTPUT text or None, GITHUB_STEP_SUMMARY text or None)."""
    out, err = io.StringIO(), io.StringIO()
    with contextlib.redirect_stdout(out), contextlib.redirect_stderr(err):
        code = version.main(env, stub)

    def read(key):
        path = Path(env[key])
        return path.read_text(encoding="utf-8") if path.exists() else None
    return code, out.getvalue(), err.getvalue(), read("GITHUB_OUTPUT"), read("GITHUB_STEP_SUMMARY")


def outputs(text):
    return dict(line.split("=", 1) for line in text.splitlines())


BAD_VALUES = ["-1", "+5", "1.5", "1e3", " 5", "5 ", "0x10", "abc", "\u0661\u0662", "1\n2", "5\n", "\u0665", "1_0"]


class KindTest(unittest.TestCase):

    def test_main_is_a_release(self):
        self.assertEqual(version.Kind("release", "off", "main"), version.kind("refs/heads/main"))

    def test_diagnostic_branch(self):
        self.assertEqual(version.Kind("diagnostic", "on", "diagnostic/camera"),
                         version.kind("refs/heads/diagnostic/camera"))

    def test_other_refs_fail_naming_the_ref(self):
        for ref in ["refs/heads/diagnostic/", "refs/heads/diagnostic/a/b", "refs/heads/mainline", "refs/heads/feature",
                    "refs/tags/v1.2.3", "refs/pull/1/merge", "refs/heads/Main", "refs/heads/diagnostic", ""]:
            with self.assertRaises(version.VersionError, msg=ref) as caught:
                version.kind(ref)
            self.assertIn(f"not on {ref}.", str(caught.exception))
            self.assertTrue(str(caught.exception).startswith("prepare-play-hsm builds a release only on main"))
            self.assertTrue(str(caught.exception).endswith("See TECHNICAL.md, Release procedure (Google Play)."))


class OffsetTest(unittest.TestCase):

    def test_empty_is_zero(self):
        self.assertEqual(0, version.offset("X", ""))

    def test_digits(self):
        for value, expected in [("0", 0), ("10000", 10000), ("007", 7), ("1" * 30, int("1" * 30))]:
            self.assertEqual(expected, version.offset("X", value), value)

    def test_every_other_value_fails_naming_the_variable_and_value(self):
        for value in BAD_VALUES:
            with self.assertRaises(version.VersionError, msg=repr(value)) as caught:
                version.offset("VERSION_RUN_OFFSET", value)
            self.assertIn(f'VERSION_RUN_OFFSET is "{value}"', str(caught.exception))


class VersionCodeTest(unittest.TestCase):

    def test_sum(self):
        self.assertEqual(10001, version.version_code(10000, 0, 1))
        self.assertEqual(1, version.version_code(0, 0, 1))
        self.assertEqual(10103, version.version_code(10000, 100, 3))
        self.assertEqual(1000, version.version_code(0, 1000, 0))

    def test_limit(self):
        self.assertEqual(2100000000, version.version_code(2099999999, 0, 1))
        self.assertEqual(2100000000, version.version_code(2099998999, 1000, 1))
        for code_offset, run_base, run in [(2100000000, 0, 1), (int("9" * 30), 0, 1), (2099999999, 0, 2),
                                           (2099999000, 1000, 1), (0, int("9" * 30), 1)]:
            with self.assertRaises(version.VersionError) as caught:
                version.version_code(code_offset, run_base, run)
            self.assertIn("is above Google Play's limit 2100000000", str(caught.exception))

    def test_message_names_the_three_parts(self):
        with self.assertRaises(version.VersionError) as caught:
            version.version_code(2099999000, 1000, 1)
        self.assertIn("versionCode 2100000001 (PLAY_VERSION_CODE_OFFSET 2099999000 + PLAY_UPLOAD_HSM_RUN_BASE 1000 + "
                      "run number 1) is above", str(caught.exception))

    def test_zero_fails(self):
        with self.assertRaises(version.VersionError) as caught:
            version.version_code(0, 0, 0)
        self.assertIn("versionCode 0 (PLAY_VERSION_CODE_OFFSET 0 + PLAY_UPLOAD_HSM_RUN_BASE 0 + run number 0) is not "
                      "above 0.", str(caught.exception))

    def test_negative_fails(self):
        with self.assertRaises(version.VersionError):
            version.version_code(0, 0, -1)


class RunNTest(unittest.TestCase):

    def test_difference(self):
        self.assertEqual(1, version.run_n(0, 712, 711))
        self.assertEqual(712, version.run_n(0, 712, 0))
        self.assertEqual(1, version.run_n(0, 713, 712))
        self.assertEqual(103, version.run_n(100, 3, 0))
        self.assertEqual(98, version.run_n(100, 3, 5))
        self.assertEqual(289, version.run_n(1000, 1, 712))

    def test_zero_and_negative_fail(self):
        for run_base, run, run_offset in [(0, 712, 712), (0, 712, 713), (0, 1, 1000), (100, 3, 103), (1000, 1, 2000)]:
            with self.assertRaises(version.VersionError, msg=(run_base, run, run_offset)) as caught:
                version.run_n(run_base, run, run_offset)
            self.assertIn(f"(PLAY_UPLOAD_HSM_RUN_BASE {run_base} + run number {run} \u2212 VERSION_RUN_OFFSET "
                          f"{run_offset})", str(caught.exception))
            self.assertIn(f"Set VERSION_RUN_OFFSET below {run_base + run}.", str(caught.exception))


class OldRunsCheckTest(unittest.TestCase):

    def test_below_the_base_or_no_run_passes(self):
        for old_run, run_base in [(0, 0), (0, 1000), (999, 1000), (1, 2)]:
            version.check_old_runs(old_run, run_base)

    def test_reaching_the_base_fails(self):
        for old_run, run_base in [(1000, 1000), (1001, 1000), (1, 0), (712, 100)]:
            with self.assertRaises(version.VersionError, msg=(old_run, run_base)) as caught:
                version.check_old_runs(old_run, run_base)
            self.assertEqual(reached(old_run, run_base), str(caught.exception))


class NamesTest(unittest.TestCase):

    def test_date(self):
        self.assertEqual("2027.01.05", version.run_date("2027-01-05T23:59:59Z"))
        self.assertEqual("2026.12.31", version.run_date("2026-12-31T00:00:00Z"))

    def test_other_formats_fail(self):
        for created in ["2027-01-05T23:59:59+00:00", "2027-1-5T23:59:59Z", "2027-01-05", "", "2027-13-05T00:00:00Z",
                        "2027-01-05T23:59:59.123Z", None, 5, ["2027-01-05T23:59:59Z"], "\u0662027-01-05T00:00:00Z"]:
            with self.assertRaises(version.VersionError, msg=repr(created)):
                version.run_date(created)

    def test_release_and_diagnostic_names(self):
        release = version.kind("refs/heads/main")
        diagnostic = version.kind("refs/heads/diagnostic/camera")
        self.assertEqual(("2027.01.05.7", "v2027.01.05.7"), version.names(release, "2027.01.05", 7))
        self.assertEqual(("2027.01.05.7-diagnostic", "diagnostic-2027.01.05.7"),
                         version.names(diagnostic, "2027.01.05", 7))
        self.assertEqual(("2027.01.05.10", "v2027.01.05.10"), version.names(release, "2027.01.05", 10))


class ApiTest(unittest.TestCase):

    def test_run_request(self):
        stub = Stub({RUN_URL: run_answer()})
        self.assertEqual(CREATED, version.run_created_at(API, REPOSITORY, RUN_ID, TOKEN, stub))
        self.assertEqual([RUN_URL], stub.urls())
        self.assertEqual([30], stub.timeouts)

    def test_headers_and_token_only_in_authorization(self):
        stub = Stub({RUN_URL: run_answer(), RUNS_URL: runs_answer(OLD_RUN), tag_url("v1"): (404, "{}")})
        version.run_created_at(API, REPOSITORY, RUN_ID, TOKEN, stub)
        version.old_run_number(API, REPOSITORY, TOKEN, stub)
        version.tag_exists(API, REPOSITORY, "v1", TOKEN, stub)
        self.assertEqual(3, len(stub.requests))
        for request in stub.requests:
            headers = {key.lower(): value for key, value in request.header_items()}
            self.assertEqual("Bearer " + TOKEN, headers["authorization"])
            self.assertEqual("application/vnd.github+json", headers["accept"])
            self.assertEqual("2022-11-28", headers["x-github-api-version"])
            self.assertEqual("keltkey-prepare-play-hsm", headers["user-agent"])
            self.assertNotIn(TOKEN, request.full_url)
            self.assertEqual("GET", request.get_method())
            self.assertIsNone(request.data)
            for key, value in headers.items():
                if key != "authorization":
                    self.assertNotIn(TOKEN, value)

    def test_run_failures(self):
        cases = [(500, "HTTP 500"), (403, "HTTP 403"), (404, "HTTP 404")]
        for status, text in cases:
            with self.assertRaises(version.VersionError, msg=status) as caught:
                version.run_created_at(API, REPOSITORY, RUN_ID, TOKEN, Stub({RUN_URL: (status, "{}")}))
            self.assertIn("Could not read the run's creation time: " + text + ".", str(caught.exception))

    def test_run_network_errors(self):
        for error, text in [(urllib.error.URLError("no route"), "no route"),
                            (socket.timeout("timed out"), "timed out")]:
            with self.assertRaises(version.VersionError) as caught:
                version.run_created_at(API, REPOSITORY, RUN_ID, TOKEN, Stub({RUN_URL: error}))
            self.assertIn("Could not read the run's creation time: " + text + ".", str(caught.exception))

    def test_run_bad_bodies(self):
        for body in ["not json", "[]", "{}", '{"created_at": 5}', '{"created_at": null}', "null", '"x"']:
            with self.assertRaises(version.VersionError, msg=body) as caught:
                version.run_created_at(API, REPOSITORY, RUN_ID, TOKEN, Stub({RUN_URL: (200, body)}))
            self.assertIn("Could not read the run's creation time:", str(caught.exception))

    def test_old_runs_request(self):
        stub = Stub({RUNS_URL: runs_answer(OLD_RUN, OLD_RUN - 1)})
        self.assertEqual(OLD_RUN, version.old_run_number(API, REPOSITORY, TOKEN, stub))
        self.assertEqual([RUNS_URL], stub.urls())
        self.assertEqual([30], stub.timeouts)

    def test_old_runs_none_or_no_file_is_zero(self):
        for answer in [runs_answer(), (200, '{"total_count": 0, "workflow_runs": []}'), (404, '{"message": "x"}')]:
            self.assertEqual(0, version.old_run_number(API, REPOSITORY, TOKEN, Stub({RUNS_URL: answer})), answer)

    def test_old_runs_failures(self):
        for answer, text in [((500, "{}"), "HTTP 500."), ((403, "{}"), "HTTP 403."), ((301, "{}"), "HTTP 301."),
                             (urllib.error.URLError("down"), "down."), (socket.timeout("timed out"), "timed out."),
                             ((200, '{"workflow_runs": [{"id": 5}]}'), "the answer is not a list of runs with a "
                                                                       "run_number"),
                             ((200, "not json"), "the answer is not"), ((200, "{}"), "the answer is not"),
                             ((200, "[]"), "the answer is not"), ((200, "null"), "the answer is not"),
                             ((200, '{"workflow_runs": {}}'), "the answer is not"),
                             ((200, '{"workflow_runs": ["x"]}'), "the answer is not"),
                             ((200, '{"workflow_runs": [{"run_number": "5"}]}'), "run_number is '5', not a whole"),
                             ((200, '{"workflow_runs": [{"run_number": null}]}'), "run_number is None, not a whole"),
                             ((200, '{"workflow_runs": [{"run_number": 1.5}]}'), "run_number is 1.5, not a whole"),
                             ((200, '{"workflow_runs": [{"run_number": true}]}'), "run_number is True, not a whole"),
                             ((200, '{"workflow_runs": [{"run_number": -1}]}'), "run_number is -1, not a whole")]:
            with self.assertRaises(version.VersionError, msg=text) as caught:
                version.old_run_number(API, REPOSITORY, TOKEN, Stub({RUNS_URL: answer}))
            self.assertIn(f"Could not read the runs of prepare-play.yml: {text}", str(caught.exception))

    def test_tag_check(self):
        url = tag_url("v2027.01.05.7")
        self.assertFalse(version.tag_exists(API, REPOSITORY, "v2027.01.05.7", TOKEN, Stub({url: (404, "{}")})))
        stub = Stub({url: (200, "{}")})
        self.assertTrue(version.tag_exists(API, REPOSITORY, "v2027.01.05.7", TOKEN, stub))
        self.assertEqual([url], stub.urls())

    def test_tag_url_is_percent_encoded(self):
        stub = Stub()
        version.tag_exists(API, REPOSITORY, "a b/c", TOKEN, stub)
        self.assertEqual([f"{API}/repos/{REPOSITORY}/git/ref/tags/a%20b%2Fc"], stub.urls())

    def test_tag_check_failures(self):
        url = tag_url("t")
        for answer, text in [((500, "{}"), "HTTP 500"), ((403, "{}"), "HTTP 403"), ((301, "{}"), "HTTP 301"),
                             (urllib.error.URLError("down"), "down"), (socket.timeout("timed out"), "timed out")]:
            with self.assertRaises(version.VersionError, msg=text) as caught:
                version.tag_exists(API, REPOSITORY, "t", TOKEN, Stub({url: answer}))
            self.assertIn(f"Could not read whether the tag t exists: {text}.", str(caught.exception))


class ReleaseFormTest(unittest.TestCase):

    def form(self, ref="refs/heads/main", **overrides):
        kind = version.kind(ref)
        version_name, tag = version.names(kind, "2027.01.05", 7)
        arguments = dict(server_url=SERVER, repository=REPOSITORY, run_id=RUN_ID, run_number="9", kind=kind, sha=SHA,
                         version_name=version_name, code=10009, tag=tag)
        arguments.update(overrides)
        return version.release_form(**arguments)

    def parts(self, url):
        base, query = url.split("?", 1)
        return base, urllib.parse.parse_qs(query, keep_blank_values=True, strict_parsing=True), query

    def test_release(self):
        base, query, raw = self.parts(self.form())
        self.assertEqual(f"{SERVER}/{REPOSITORY}/releases/new", base)
        self.assertEqual(["v2027.01.05.7"], query["tag"])
        self.assertEqual(["v2027.01.05.7"], query["title"])
        self.assertEqual([SHA], query["target"])
        self.assertNotIn("prerelease", query)
        self.assertEqual(["tag", "target", "title", "body"], [pair.split("=")[0] for pair in raw.split("&")])
        self.assertEqual([f"Prepared by [prepare-play-hsm run #9]({SERVER}/{REPOSITORY}/actions/runs/{RUN_ID}) from "
                          f"`main` at {SHA}: versionName `2027.01.05.7`, versionCode 10009."], query["body"])

    def test_diagnostic(self):
        _, query, raw = self.parts(self.form("refs/heads/diagnostic/camera"))
        self.assertEqual(["diagnostic-2027.01.05.7"], query["tag"])
        self.assertEqual(["diagnostic-2027.01.05.7"], query["title"])
        self.assertEqual(["1"], query["prerelease"])
        self.assertEqual(["tag", "target", "title", "prerelease", "body"],
                         [pair.split("=")[0] for pair in raw.split("&")])
        body = query["body"][0]
        self.assertTrue(body.startswith("Prepared by [prepare-play-hsm run #9]("), body)
        self.assertIn("from `diagnostic/camera` at " + SHA, body)
        self.assertIn("versionName `2027.01.05.7-diagnostic`, versionCode 10009.", body)
        self.assertTrue(body.endswith("\nA diagnostic build with log messages, for its own testing track only."))

    def test_special_characters_arrive_unchanged_apart_from_the_backtick(self):
        _, query, raw = self.parts(self.form("refs/heads/diagnostic/a`b&c#d e%f=g?h"))
        self.assertIn("from `diagnostic/a'b&c#d e%f=g?h` at", query["body"][0])
        allowed = set("ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789-._~%&=?/:")
        self.assertTrue(set(raw + SERVER + REPOSITORY) <= allowed, set(raw) - allowed)
        self.assertEqual(5, len(raw.split("&")))


class SummaryTest(unittest.TestCase):

    def test_summary_rows(self):
        kind = version.kind("refs/heads/diagnostic/a`b")
        text = version.summary("9", kind, SHA, 10109, 10000, 100, "2027.01.05.107-diagnostic",
                               "diagnostic-2027.01.05.107", "2027.01.05", 107, 2)
        self.assertEqual("### Version of run #9\n| | |\n|---|---|\n"
                         "| Kind | diagnostic build from `diagnostic/a'b` |\n"
                         "| Commit | `0123456` |\n"
                         "| Run base | 100 (PLAY_UPLOAD_HSM_RUN_BASE) |\n"
                         "| versionCode | 10109 (PLAY_VERSION_CODE_OFFSET 10000 + PLAY_UPLOAD_HSM_RUN_BASE 100 + run "
                         "number 9) |\n"
                         "| versionName | `2027.01.05.107-diagnostic` |\n"
                         "| Tag | `diagnostic-2027.01.05.107`, created when the release is published from the link of "
                         "the job release-link |\n"
                         "| Date | 2027-01-05, the run's creation (UTC) |\n"
                         "| n | 107 (PLAY_UPLOAD_HSM_RUN_BASE 100 + run number 9 \u2212 VERSION_RUN_OFFSET 2) |\n"
                         "| LOGGING | on |\n", text)

    def test_release_kind_row(self):
        text = version.summary("9", version.kind("refs/heads/main"), SHA, 9, 0, 0, "n", "t", "2027.01.05", 9, 0)
        self.assertIn("| Kind | release from main |\n", text)
        self.assertIn("| LOGGING | off |\n", text)
        self.assertIn("| Run base | 0 (PLAY_UPLOAD_HSM_RUN_BASE) |\n", text)


class EscapeTest(unittest.TestCase):

    def test_escape(self):
        self.assertEqual("a%25b%0Dc%0Ad", version.escape_data("a%b\rc\nd"))


class MainTest(unittest.TestCase):
    """main() with the run base BASE and prepare-play.yml's latest run OLD_RUN unless a test says otherwise."""

    def run_in_tmp(self, stub, **env):
        env.setdefault("run_base", BASE)
        with tempfile.TemporaryDirectory() as tmp:
            return run_main(env_for(tmp, **env), stub)

    def stub(self, tag=None, created=CREATED, old=runs_answer(OLD_RUN)):
        answers = {RUN_URL: run_answer(created), RUNS_URL: old}
        if tag:
            answers[tag_url(tag)] = (200, "{}")
        return Stub(answers)

    def test_release(self):
        stub = self.stub()
        code, out, err, output, summary = self.run_in_tmp(stub, code_offset="10000", run_number="7")
        self.assertEqual((0, "", ""), (code, out, err))
        values = outputs(output)
        self.assertEqual(["version-code", "version-name", "logging", "tag", "release-form"], list(values))
        self.assertEqual("11007", values["version-code"])
        self.assertEqual("2027.01.05.1007", values["version-name"])
        self.assertEqual("off", values["logging"])
        self.assertEqual("v2027.01.05.1007", values["tag"])
        self.assertTrue(values["release-form"].startswith(
            f"{SERVER}/{REPOSITORY}/releases/new?tag=v2027.01.05.1007&"))
        self.assertIn("| Run base | 1000 (PLAY_UPLOAD_HSM_RUN_BASE) |", summary)
        self.assertIn("| versionCode | 11007 (PLAY_VERSION_CODE_OFFSET 10000 + PLAY_UPLOAD_HSM_RUN_BASE 1000 + run "
                      "number 7) |", summary)
        self.assertIn("| n | 1007 (PLAY_UPLOAD_HSM_RUN_BASE 1000 + run number 7 \u2212 VERSION_RUN_OFFSET 0) |",
                      summary)
        self.assertEqual([RUN_URL, RUNS_URL, tag_url("v2027.01.05.1007")], stub.urls())

    def test_release_form_names_prepare_play_hsm(self):
        _, _, _, output, _ = self.run_in_tmp(self.stub(), code_offset="10000", run_number="7")
        query = urllib.parse.parse_qs(outputs(output)["release-form"].split("?", 1)[1])
        self.assertEqual([f"Prepared by [prepare-play-hsm run #7]({SERVER}/{REPOSITORY}/actions/runs/{RUN_ID}) from "
                          f"`main` at {SHA}: versionName `2027.01.05.1007`, versionCode 11007."], query["body"])

    def test_diagnostic(self):
        code, _, _, output, _ = self.run_in_tmp(self.stub(), ref="refs/heads/diagnostic/camera", code_offset="10000",
                                                run_number="8")
        values = outputs(output)
        self.assertEqual(0, code)
        self.assertEqual(("11008", "2027.01.05.1008-diagnostic", "on", "diagnostic-2027.01.05.1008"),
                         (values["version-code"], values["version-name"], values["logging"], values["tag"]))
        self.assertIn("prerelease=1", values["release-form"])

    def test_run_offset_changes_n_and_not_the_code(self):
        _, _, _, output, summary = self.run_in_tmp(self.stub(), code_offset="10000", run_offset="5", run_number="9")
        values = outputs(output)
        self.assertEqual("11009", values["version-code"])
        self.assertEqual("2027.01.05.1004", values["version-name"])
        self.assertIn("| n | 1004 (PLAY_UPLOAD_HSM_RUN_BASE 1000 + run number 9 \u2212 VERSION_RUN_OFFSET 5) |",
                      summary)

    def test_both_offsets_absent_or_empty(self):
        for env in [{}, {"code_offset": "", "run_offset": ""}]:
            code, out, err, output, _ = self.run_in_tmp(self.stub(), run_number="3", **env)
            self.assertEqual((0, "", ""), (code, out, err), env)
            self.assertEqual(["1003", "2027.01.05.1003"],
                             [outputs(output)["version-code"], outputs(output)["version-name"]])

    def test_run_base_absent_or_empty_is_zero(self):
        for run_base in [None, ""]:
            code, out, err, output, summary = self.run_in_tmp(self.stub(old=runs_answer()), code_offset="10000",
                                                              run_number="3", run_base=run_base)
            self.assertEqual((0, "", ""), (code, out, err), run_base)
            self.assertEqual(["10003", "2027.01.05.3"],
                             [outputs(output)["version-code"], outputs(output)["version-name"]])
            self.assertIn("| Run base | 0 (PLAY_UPLOAD_HSM_RUN_BASE) |", summary)

    def test_run_base_100_and_run_3(self):
        stub = self.stub(old=runs_answer(99))
        code, _, _, output, summary = self.run_in_tmp(stub, code_offset="10000", run_offset="5", run_number="3",
                                                      run_base="100")
        self.assertEqual(0, code)
        self.assertEqual(["10103", "2027.01.05.98", "v2027.01.05.98"],
                         [outputs(output)[key] for key in ("version-code", "version-name", "tag")])
        self.assertIn("| Run base | 100 (PLAY_UPLOAD_HSM_RUN_BASE) |", summary)
        self.assertIn("| versionCode | 10103 (PLAY_VERSION_CODE_OFFSET 10000 + PLAY_UPLOAD_HSM_RUN_BASE 100 + run "
                      "number 3) |", summary)
        self.assertIn("| n | 98 (PLAY_UPLOAD_HSM_RUN_BASE 100 + run number 3 \u2212 VERSION_RUN_OFFSET 5) |", summary)

    def test_example_with_run_offset(self):
        code, _, _, output, _ = self.run_in_tmp(self.stub(created="2027-01-02T08:00:00Z"), code_offset="10000",
                                                run_offset="712", run_number="1")
        self.assertEqual(0, code)
        self.assertEqual(["11001", "2027.01.02.289", "v2027.01.02.289"],
                         [outputs(output)[key] for key in ("version-code", "version-name", "tag")])

    def test_same_inputs_give_the_same_outputs(self):
        first = self.run_in_tmp(self.stub(), code_offset="10000")[3]
        second = self.run_in_tmp(self.stub(), code_offset="10000")[3]
        self.assertEqual(first, second)

    def test_versioncode_limit(self):
        self.assertEqual("2100000000", outputs(self.run_in_tmp(self.stub(), code_offset="2099998999",
                                                                run_number="1")[3])["version-code"])
        for code_offset, run_base, run in [("2099999000", BASE, "1"), ("9" * 30, BASE, "1"), ("0", "9" * 30, "1"),
                                           ("0", "0", "0"), ("0", "", "0")]:
            stub = self.stub()
            code, out, _, output, summary = self.run_in_tmp(stub, code_offset=code_offset, run_number=run,
                                                            run_offset="0", run_base=run_base)
            self.assertEqual(1, code, (code_offset, run_base, run))
            self.assertTrue(out.startswith("::error::versionCode "), out)
            self.assertEqual((None, None), (output, summary))
            self.assertEqual([], stub.requests)

    def test_n_failures(self):
        for run_offset in ["1712", "1713"]:
            stub = self.stub()
            code, out, _, output, _ = self.run_in_tmp(stub, run_number="712", run_offset=run_offset)
            self.assertEqual(1, code)
            self.assertIn("::error::n is ", out)
            self.assertIn("Set VERSION_RUN_OFFSET below 1712.", out)
            self.assertIsNone(output)
            self.assertEqual([], stub.requests)
        code, _, _, output, _ = self.run_in_tmp(self.stub(), run_number="712", run_offset="1711")
        self.assertEqual((0, "2027.01.05.1"), (code, outputs(output)["version-name"]))

    def test_bad_variables_fail_without_output_or_request(self):
        for name, variable in [("code_offset", "PLAY_VERSION_CODE_OFFSET"), ("run_offset", "VERSION_RUN_OFFSET"),
                               ("run_base", "PLAY_UPLOAD_HSM_RUN_BASE")]:
            for value in BAD_VALUES:
                stub = self.stub()
                code, out, _, output, summary = self.run_in_tmp(stub, **{name: value})
                self.assertEqual(1, code, (variable, value))
                self.assertEqual(1, out.count("\n"), out)
                self.assertTrue(out.startswith(f"::error::{variable} is "), out)
                self.assertEqual((None, None), (output, summary))
                self.assertEqual([], stub.requests, (variable, value))

    def test_run_base_not_digits_names_it(self):
        code, out, _, _, _ = self.run_in_tmp(self.stub(), run_base="1k")
        self.assertEqual(1, code)
        self.assertEqual('::error::PLAY_UPLOAD_HSM_RUN_BASE is "1k"; it must be a whole number of decimal digits, 0 or '
                         'more, or unset. See TECHNICAL.md, Release procedure (Google Play).\n', out)

    def test_bad_ref_fails_without_request(self):
        for ref in ["refs/heads/feature", "refs/tags/v1", "refs/heads/diagnostic/a/b"]:
            stub = self.stub()
            code, out, _, output, _ = self.run_in_tmp(stub, ref=ref)
            self.assertEqual(1, code)
            self.assertTrue(out.startswith("::error::prepare-play-hsm builds a release only on main"), out)
            self.assertIn(f"not on {ref}.", out)
            self.assertIsNone(output)
            self.assertEqual([], stub.requests)

    def test_old_runs_below_the_base_pass(self):
        for old in [runs_answer(), runs_answer(999, 998), (404, '{"message": "Not Found"}'), None]:
            stub = self.stub(old=old) if old else Stub({RUN_URL: run_answer()})   # None: the stub's default 404
            code, out, err, output, _ = self.run_in_tmp(stub, code_offset="10000", run_number="7")
            self.assertEqual((0, "", ""), (code, out, err), old)
            self.assertEqual("11007", outputs(output)["version-code"])
            self.assertIn(RUNS_URL, stub.urls())

    def test_old_runs_reaching_the_base_fail(self):
        for old_run, run_base in [(1000, "1000"), (1001, "1000"), (1, ""), (5, "0")]:
            stub = self.stub(old=runs_answer(old_run))
            code, out, _, output, summary = self.run_in_tmp(stub, run_base=run_base)
            self.assertEqual(1, code, (old_run, run_base))
            self.assertEqual(f"::error::{reached(old_run, int(run_base or 0))}\n", out)
            self.assertEqual((None, None), (output, summary))
            self.assertEqual([RUN_URL, RUNS_URL], stub.urls())        # no tag check

    def test_existing_tag_fails_naming_it(self):
        for ref, tag in [("refs/heads/main", "v2027.01.05.1007"),
                         ("refs/heads/diagnostic/x", "diagnostic-2027.01.05.1007")]:
            code, out, _, output, summary = self.run_in_tmp(self.stub(tag), ref=ref)
            self.assertEqual(1, code)
            self.assertIn(f"::error::The tag {tag} already exists, so this run's release would not be new. Start a new "
                          f"run.", out)
            self.assertEqual((None, None), (output, summary))

    def test_api_failures(self):
        tag = tag_url("v2027.01.05.1007")
        old = runs_answer(OLD_RUN)
        cases = [({RUN_URL: (500, "{}")}, "Could not read the run's creation time: HTTP 500."),
                 ({RUN_URL: socket.timeout("timed out")}, "Could not read the run's creation time: timed out."),
                 ({RUN_URL: run_answer("yesterday")}, "Could not read the run's creation time:"),
                 ({RUN_URL: (200, "[]")}, "Could not read the run's creation time:"),
                 ({RUN_URL: run_answer(), RUNS_URL: (500, "{}")}, "Could not read the runs of prepare-play.yml: "
                                                                  "HTTP 500."),
                 ({RUN_URL: run_answer(), RUNS_URL: (200, '{"workflow_runs": [{"id": 1}]}')},
                  "Could not read the runs of prepare-play.yml: the answer is not a list of runs with a run_number"),
                 ({RUN_URL: run_answer(), RUNS_URL: urllib.error.URLError("down")},
                  "Could not read the runs of prepare-play.yml: down."),
                 ({RUN_URL: run_answer(), RUNS_URL: old, tag: (500, "{}")},
                  "Could not read whether the tag v2027.01.05.1007 exists: HTTP 500."),
                 ({RUN_URL: run_answer(), RUNS_URL: old, tag: urllib.error.URLError("down")},
                  "Could not read whether the tag v2027.01.05.1007 exists: down.")]
        for answers, text in cases:
            code, out, _, output, summary = self.run_in_tmp(Stub(answers))
            self.assertEqual(1, code, text)
            self.assertEqual(f"::error::{text}", out.strip()[:len(text) + 9], out)
            self.assertEqual((None, None), (output, summary))

    def test_unexpected_errors(self):
        with tempfile.TemporaryDirectory() as tmp:
            env = env_for(tmp, run_number="x7", run_base=BASE)
            code, out, err, output, _ = run_main(env, self.stub())
        self.assertEqual(1, code)
        self.assertTrue(out.startswith("::error::The version script failed: GITHUB_RUN_NUMBER is 'x7'"), out)
        self.assertIn("Traceback", err)
        self.assertIsNone(output)
        with tempfile.TemporaryDirectory() as tmp:
            env = env_for(tmp, run_base=BASE)
            del env["GITHUB_SHA"]
            code, out, _, output, _ = run_main(env, self.stub())
        self.assertEqual(1, code)
        self.assertTrue(out.startswith("::error::The version script failed:"), out)
        self.assertIsNone(output)

    def test_a_line_break_in_a_value_gives_one_escaped_line(self):
        for name in ["code_offset", "run_base"]:
            _, out, _, _, _ = self.run_in_tmp(self.stub(), **{name: "1\n::notice::x"})
            self.assertEqual(1, out.count("\n"), name)
            self.assertIn("%0A::notice::x", out)

    def test_token_is_never_printed(self):
        for kwargs in [{}, {"code_offset": "x"}, {"run_offset": "9"}, {"run_base": "x"}, {"run_base": "1"},
                       {"run_base": ""}]:
            _, out, err, output, summary = self.run_in_tmp(self.stub(), **kwargs)
            for text in (out, err, output or "", summary or ""):
                self.assertNotIn(TOKEN, text)


if __name__ == "__main__":
    unittest.main()
