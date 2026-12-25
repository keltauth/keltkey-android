#!/usr/bin/env python3
"""The version of a Google Play build started by hand (prepare-play M2, M5, M7, M9-M14, T2-T6), for the job version of
prepare-play-hsm.yml: the copy of .github/workflows/prepare-play/version.py with the run base (cloud-hsm-signing M22,
M23, T2, design §5). Citations without a spec name are prepare-play's.

Usage: python3 .github/workflows/prepare-play-hsm/version.py (no arguments), run from the repository root.

The ref of the run decides the kind (T5): refs/heads/main is a release (LOGGING off), refs/heads/diagnostic/<topic> a
diagnostic build (LOGGING on); any other ref fails the run. The count is PLAY_UPLOAD_HSM_RUN_BASE + the run number
(cloud-hsm-signing M22); versionCode is PLAY_VERSION_CODE_OFFSET + the count (M9, M10), n is the count -
VERSION_RUN_OFFSET (M12). The three variables count as 0 when empty and otherwise must be decimal digits only (M14,
T6; cloud-hsm-signing T2). The run fails when the latest run number of prepare-play.yml is not below the run base
(cloud-hsm-signing M22). The date is the run's created_at in UTC (M11, T3). The versionName is <date>.<n>, with
-diagnostic for a diagnostic build, and the tag v<versionName> or diagnostic-<date>.<n> (M13). The run fails when the
tag already exists (M5, T4).

Inputs (environment): GITHUB_REF, GITHUB_RUN_NUMBER, GITHUB_RUN_ID, GITHUB_API_URL, GITHUB_SERVER_URL,
GITHUB_REPOSITORY, GITHUB_SHA, GITHUB_TOKEN (the job's token, contents: read and actions: read),
PLAY_VERSION_CODE_OFFSET, VERSION_RUN_OFFSET, PLAY_UPLOAD_HSM_RUN_BASE (a missing key counts as empty), GITHUB_OUTPUT,
GITHUB_STEP_SUMMARY.

On success it appends a table to GITHUB_STEP_SUMMARY, then version-code=, version-name=, logging=, tag= and
release-form= to GITHUB_OUTPUT and exits 0. On failure it prints one ::error:: line, writes nothing to GITHUB_OUTPUT
and exits 1. It never writes a warning. Python 3.8+ standard library only.
"""

import collections
import datetime
import json
import os
import re
import sys
import traceback
import urllib.error
import urllib.parse
import urllib.request

MAX_VERSION_CODE = 2100000000
CREATED_AT = re.compile(r"[0-9]{4}-[0-9]{2}-[0-9]{2}T[0-9]{2}:[0-9]{2}:[0-9]{2}Z")
CREATED_AT_FORMAT = "%Y-%m-%dT%H:%M:%SZ"
DIAGNOSTIC_REF = re.compile(r"refs/heads/diagnostic/([^/]+)")
PROCEDURE = " See TECHNICAL.md, Release procedure (Google Play)."
RUN_TIME = "the run's creation time"
OLD_RUNS = "the runs of prepare-play.yml"

Kind = collections.namedtuple("Kind", "name logging branch")


class VersionError(Exception):
    """A failure with a message for the run's annotation."""


def kind(ref):
    """The Kind of a run's ref (T5); anything but main and diagnostic/<topic> fails."""
    if ref == "refs/heads/main":
        return Kind(name="release", logging="off", branch="main")
    match = DIAGNOSTIC_REF.fullmatch(ref)
    if match:
        return Kind(name="diagnostic", logging="on", branch="diagnostic/" + match.group(1))
    raise VersionError(f"prepare-play-hsm builds a release only on main and a diagnostic build only on a branch "
                       f"diagnostic/<topic>, not on {ref}." + PROCEDURE)


def offset(name, value):
    """The value of a repository variable (M10, M12, M14, T6): empty is 0, otherwise decimal digits only."""
    if value == "":
        return 0
    if re.fullmatch(r"[0-9]+", value) is None:
        raise VersionError(f'{name} is "{value}"; it must be a whole number of decimal digits, 0 or more, or unset.'
                           + PROCEDURE)
    return int(value)


def version_code(code_offset, run_base, run_number):
    """PLAY_VERSION_CODE_OFFSET + PLAY_UPLOAD_HSM_RUN_BASE + the run number (M9; cloud-hsm-signing M22), which must be
    above 0 and at most Play's limit (M10, M14)."""
    code = code_offset + run_base + run_number
    where = f"(PLAY_VERSION_CODE_OFFSET {code_offset} + PLAY_UPLOAD_HSM_RUN_BASE {run_base} + run number {run_number})"
    if code <= 0:
        raise VersionError(f"versionCode {code} {where} is not above 0." + PROCEDURE)
    if code > MAX_VERSION_CODE:
        raise VersionError(f"versionCode {code} {where} is above Google Play's limit {MAX_VERSION_CODE}." + PROCEDURE)
    return code


def run_n(run_base, run_number, run_offset):
    """PLAY_UPLOAD_HSM_RUN_BASE + the run number - VERSION_RUN_OFFSET (M12; cloud-hsm-signing M22), which must be 1 or
    more."""
    count = run_base + run_number
    n = count - run_offset
    if n <= 0:
        raise VersionError(f"n is {n} (PLAY_UPLOAD_HSM_RUN_BASE {run_base} + run number {run_number} \u2212 "
                           f"VERSION_RUN_OFFSET {run_offset}); it must be 1 or more. Set VERSION_RUN_OFFSET below "
                           f"{count}." + PROCEDURE)
    return n


def run_date(created_at):
    """YYYY.MM.DD of the run's created_at in UTC (M11, T3)."""
    if not isinstance(created_at, str) or CREATED_AT.fullmatch(created_at) is None:
        raise VersionError(f"Could not read {RUN_TIME}: created_at is {created_at!r}, not of the form "
                           f"YYYY-MM-DDTHH:MM:SSZ.")
    try:
        moment = datetime.datetime.strptime(created_at, CREATED_AT_FORMAT)
    except ValueError as error:
        raise VersionError(f"Could not read {RUN_TIME}: {error}.")
    return f"{moment.year:04d}.{moment.month:02d}.{moment.day:02d}"


def names(kind, date, n):
    """(versionName, tag) of a kind (M13)."""
    if kind.name == "release":
        return f"{date}.{n}", f"v{date}.{n}"
    return f"{date}.{n}-diagnostic", f"diagnostic-{date}.{n}"


def release_form(server_url, repository, run_id, run_number, kind, sha, version_name, code, tag):
    """The link to GitHub's release form, filled in (M7, M21)."""
    branch = kind.branch.replace("`", "'")
    body = (f"Prepared by [prepare-play-hsm run #{run_number}]({server_url}/{repository}/actions/runs/{run_id}) "
            f"from `{branch}` at {sha}: versionName `{version_name}`, versionCode {code}.")
    if kind.name == "diagnostic":
        body += "\nA diagnostic build with log messages, for its own testing track only."
    parameters = [("tag", tag), ("target", sha), ("title", tag)]
    if kind.name == "diagnostic":
        parameters.append(("prerelease", "1"))
    parameters.append(("body", body))
    query = "&".join(f"{key}={urllib.parse.quote(value, safe='')}" for key, value in parameters)
    return f"{server_url}/{repository}/releases/new?{query}"


def api_get(url, token, urlopen):
    """One GET without retry (T3): (status, body). An HTTP error gives its status; a network error raises OSError."""
    request = urllib.request.Request(url, headers={
        "Accept": "application/vnd.github+json",
        "Authorization": f"Bearer {token}",
        "X-GitHub-Api-Version": "2022-11-28",
        "User-Agent": "keltkey-prepare-play-hsm"})
    try:
        with urlopen(request, timeout=30) as response:
            return response.status, response.read().decode("utf-8", "replace")
    except urllib.error.HTTPError as error:
        try:
            body = error.read().decode("utf-8", "replace")
        except Exception:
            body = ""
        return error.code, body


def read_api(what, url, token, urlopen):
    """api_get with a network failure turned into a VersionError about `what`."""
    try:
        return api_get(url, token, urlopen)
    except OSError as error:
        raise VersionError(f"Could not read {what}: {getattr(error, 'reason', None) or error}.")


def run_created_at(api_url, repository, run_id, token, urlopen):
    """The run's created_at (M11, T3), the same for every attempt."""
    status, body = read_api(RUN_TIME, f"{api_url}/repos/{repository}/actions/runs/{run_id}", token, urlopen)
    if status != 200:
        raise VersionError(f"Could not read {RUN_TIME}: HTTP {status}.")
    try:
        created_at = json.loads(body)["created_at"]
    except (ValueError, KeyError, TypeError) as error:
        raise VersionError(f"Could not read {RUN_TIME}: the answer is not a run with a created_at ({error!r}).")
    if not isinstance(created_at, str):
        raise VersionError(f"Could not read {RUN_TIME}: created_at is not a string.")
    return created_at


def old_run_number(api_url, repository, token, urlopen):
    """The latest run number of prepare-play.yml (cloud-hsm-signing M22, design §5): 0 when it has no run or the file
    does not exist (404); anything else fails. The runs are listed newest first."""
    url = f"{api_url}/repos/{repository}/actions/workflows/prepare-play.yml/runs?per_page=1"
    status, body = read_api(OLD_RUNS, url, token, urlopen)
    if status == 404:
        return 0
    if status != 200:
        raise VersionError(f"Could not read {OLD_RUNS}: HTTP {status}.")
    try:
        runs = json.loads(body)["workflow_runs"]
        if not isinstance(runs, list):
            raise TypeError("workflow_runs is not a list")
        if not runs:
            return 0
        number = runs[0]["run_number"]
    except (ValueError, KeyError, TypeError) as error:
        raise VersionError(f"Could not read {OLD_RUNS}: the answer is not a list of runs with a run_number "
                           f"({error!r}).")
    if not isinstance(number, int) or isinstance(number, bool) or number < 0:
        raise VersionError(f"Could not read {OLD_RUNS}: run_number is {number!r}, not a whole number.")
    return number


def check_old_runs(old_run, run_base):
    """Fails when prepare-play.yml has a run whose number is not below the run base (cloud-hsm-signing M22, R4.3), so
    that the versions of the two workflows never repeat. 0 is no run at all."""
    if old_run > 0 and old_run >= run_base:
        raise VersionError(f"prepare-play.yml has reached run #{old_run}, which is not below PLAY_UPLOAD_HSM_RUN_BASE "
                           f"{run_base}, so the versions of the two workflows could repeat. Set "
                           f"PLAY_UPLOAD_HSM_RUN_BASE above {old_run} (with room for the changeover). See "
                           f"TECHNICAL.md, Changeover.")


def tag_exists(api_url, repository, tag, token, urlopen):
    """Whether the tag exists (M5, T4): 404 is free, 200 taken, anything else fails."""
    what = f"whether the tag {tag} exists"
    url = f"{api_url}/repos/{repository}/git/ref/tags/{urllib.parse.quote(tag, safe='')}"
    status, _ = read_api(what, url, token, urlopen)
    if status == 200:
        return True
    if status == 404:
        return False
    raise VersionError(f"Could not read {what}: HTTP {status}.")


def summary(run_number, kind, sha, code, code_offset, run_base, version_name, tag, created_at_date, n, run_offset):
    """The job summary (§5.5), with the run base (cloud-hsm-signing M22, design §5). A backtick in the branch is
    replaced, as in the release text."""
    branch = kind.branch.replace("`", "'")
    shown = "release from main" if kind.name == "release" else f"diagnostic build from `{branch}`"
    lines = [f"### Version of run #{run_number}", "| | |", "|---|---|",
             f"| Kind | {shown} |",
             f"| Commit | `{sha[:7]}` |",
             f"| Run base | {run_base} (PLAY_UPLOAD_HSM_RUN_BASE) |",
             f"| versionCode | {code} (PLAY_VERSION_CODE_OFFSET {code_offset} + PLAY_UPLOAD_HSM_RUN_BASE {run_base} + "
             f"run number {run_number}) |",
             f"| versionName | `{version_name}` |",
             f"| Tag | `{tag}`, created when the release is published from the link of the job release-link |",
             f"| Date | {created_at_date.replace('.', '-')}, the run's creation (UTC) |",
             f"| n | {n} (PLAY_UPLOAD_HSM_RUN_BASE {run_base} + run number {run_number} \u2212 VERSION_RUN_OFFSET "
             f"{run_offset}) |",
             f"| LOGGING | {kind.logging} |"]
    return "\n".join(lines) + "\n"


def escape_data(text):
    """Keeps a message one workflow command."""
    return text.replace("%", "%25").replace("\r", "%0D").replace("\n", "%0A")


def main(env, urlopen):
    try:
        run_kind = kind(env["GITHUB_REF"])
        code_offset = offset("PLAY_VERSION_CODE_OFFSET", env.get("PLAY_VERSION_CODE_OFFSET", ""))
        run_offset = offset("VERSION_RUN_OFFSET", env.get("VERSION_RUN_OFFSET", ""))
        run_base = offset("PLAY_UPLOAD_HSM_RUN_BASE", env.get("PLAY_UPLOAD_HSM_RUN_BASE", ""))
        run_number_text = env["GITHUB_RUN_NUMBER"]
        if re.fullmatch(r"[0-9]+", run_number_text) is None:
            raise ValueError(f"GITHUB_RUN_NUMBER is {run_number_text!r}, not a number")
        run_number = int(run_number_text)
        code = version_code(code_offset, run_base, run_number)
        n = run_n(run_base, run_number, run_offset)
        api_url, repository, token = env["GITHUB_API_URL"], env["GITHUB_REPOSITORY"], env["GITHUB_TOKEN"]
        run_id, sha = env["GITHUB_RUN_ID"], env["GITHUB_SHA"]
        date = run_date(run_created_at(api_url, repository, run_id, token, urlopen))
        version_name, tag = names(run_kind, date, n)
        check_old_runs(old_run_number(api_url, repository, token, urlopen), run_base)
        if tag_exists(api_url, repository, tag, token, urlopen):
            raise VersionError(f"The tag {tag} already exists, so this run's release would not be new. Start a new run."
                               + PROCEDURE)
        form = release_form(env["GITHUB_SERVER_URL"], repository, run_id, run_number, run_kind, sha, version_name,
                            code, tag)
        # The output comes last, after every check and the summary, so a failed run never has one.
        with open(env["GITHUB_STEP_SUMMARY"], "a", encoding="utf-8") as file:
            file.write(summary(run_number, run_kind, sha, code, code_offset, run_base, version_name, tag, date, n,
                               run_offset))
        with open(env["GITHUB_OUTPUT"], "a", encoding="utf-8") as file:
            file.write(f"version-code={code}\nversion-name={version_name}\nlogging={run_kind.logging}\n"
                       f"tag={tag}\nrelease-form={form}\n")
        return 0
    except VersionError as error:
        message = str(error)
    except Exception as error:                      # every other failure becomes one annotation too
        message = f"The version script failed: {error}"
        traceback.print_exc()
    print("::error::" + escape_data(message), flush=True)
    return 1


if __name__ == "__main__":
    sys.exit(main(os.environ, urllib.request.urlopen))
