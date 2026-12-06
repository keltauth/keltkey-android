#!/usr/bin/env python3
"""The version of a Google Play release build (play-release-build M2, M3, T2), for the job version of
play-release.yml.

Usage: python3 .github/workflows/play-release/version.py (no arguments), run from the repository root of a checkout
with the full history.

The tag of the published GitHub release decides the build. A release tag vX.Y.Z (each part 0 to 99, without leading
zeros) must be on main (T5) and gives LOGGING off, versionName X.Y.Z and versionCode (X*10000 + Y*100 + Z) * 100. A
diagnostic tag diagnostic-N (N from 1, without leading zeros) may be on any commit and gives LOGGING on, versionName
diagnostic-N and versionCode b + n: b is the versionCode of the newest release vX.Y.Z published before this run's
release (0 without one), n the number of diagnostic releases published after it, this one included (at most 99).
Only the releases published up to this run's release count, so a re-run gives the same versionCode (T4).

Inputs (environment): GITHUB_EVENT_PATH (the payload's release.id and release.tag_name), GITHUB_SHA, GITHUB_API_URL,
GITHUB_REPOSITORY, GITHUB_TOKEN (the job's token, contents: read), GITHUB_OUTPUT, GITHUB_STEP_SUMMARY.

On success it appends version-code=, version-name= and logging= to GITHUB_OUTPUT and a table to GITHUB_STEP_SUMMARY
and exits 0. On failure it prints one ::error:: line, writes nothing to GITHUB_OUTPUT and exits 1.
Python 3.8+ standard library and git only.
"""

import collections
import datetime
import json
import os
import re
import subprocess
import sys
import traceback
import urllib.error
import urllib.request

RELEASE_TAG = re.compile(r"v(0|[1-9][0-9]?)\.(0|[1-9][0-9]?)\.(0|[1-9][0-9]?)")
DIAGNOSTIC_TAG = re.compile(r"diagnostic-[1-9][0-9]{0,8}")
PUBLISHED_AT = "%Y-%m-%dT%H:%M:%SZ"
MAX_N = 99
MAX_PAGES = 100
PROCEDURE = "TECHNICAL.md, Release procedure (Google Play)"
TAG_PROBLEM = ("{} is not a release tag vX.Y.Z (each part 0 to 99, without leading zeros) or a diagnostic tag "
               "diagnostic-N (N from 1, without leading zeros). See " + PROCEDURE + ".")
NEXT_PAGE = re.compile(r'<([^>]*)>\s*;\s*rel="next"')

Tag = collections.namedtuple("Tag", "kind code name")
Version = collections.namedtuple("Version", "code name logging base n")


class VersionError(Exception):
    """A failure with a message for the run's annotation."""


def parse_tag(tag):
    """The Tag of a release or diagnostic tag, None for any other tag (T3). The whole tag must match, case-sensitive."""
    match = RELEASE_TAG.fullmatch(tag)
    if match:
        x, y, z = (int(part) for part in match.groups())
        return Tag(kind="release", code=(x * 10000 + y * 100 + z) * 100, name=f"{x}.{y}.{z}")
    if DIAGNOSTIC_TAG.fullmatch(tag):
        return Tag(kind="diagnostic", code=None, name=tag)
    return None


def published_order(releases):
    """The published releases in publish order: drafts and entries without published_at dropped, sorted by
    published_at and then by id (T4)."""
    keyed = []
    for release in releases:
        published_at = release.get("published_at")
        if release["draft"] or published_at is None:
            continue
        try:
            time = datetime.datetime.strptime(published_at, PUBLISHED_AT)
        except (TypeError, ValueError):
            raise VersionError(f"Release {release['id']} has a publish time in an unknown format: "
                               f"{published_at}.") from None
        keyed.append(((time, release["id"]), release))
    keyed.sort(key=lambda entry: entry[0])
    return [release for _, release in keyed]


def compute(release_id, tag, releases, repository=None):
    """The Version of the tag. A diagnostic tag counts the releases published up to and including the one whose id is
    release_id; repository only names the repository in the message when that release is missing."""
    parsed = parse_tag(tag)
    if parsed is None:
        raise VersionError(TAG_PROBLEM.format(tag))
    if parsed.kind == "release":
        if parsed.code == 0:
            raise VersionError("v0.0.0 gives versionCode 0, which Android does not accept.")
        return Version(code=parsed.code, name=parsed.name, logging="off", base=None, n=None)
    ordered = published_order(releases)
    ids = [release["id"] for release in ordered]
    if release_id not in ids:
        raise VersionError(f"Release {release_id} ({tag}) is not among the published releases of {repository}. If it "
                           "was published just now, re-run the job; otherwise it was deleted or turned back into a "
                           f"draft ({PROCEDURE}).")
    before = ordered[:ids.index(release_id)]
    base, b, start = None, 0, 0
    for index, release in enumerate(before):
        counted = parse_tag(release["tag_name"])
        if counted is not None and counted.kind == "release":
            base, b, start = release["tag_name"], counted.code, index + 1
    n = 1
    for release in before[start:]:
        counted = parse_tag(release["tag_name"])
        if counted is not None and counted.kind == "diagnostic":
            n += 1
    if n > MAX_N:
        where = f"after {base}" if base is not None else "before the first release"
        raise VersionError(f"{tag} would be diagnostic build {n} {where}; at most {MAX_N} fit before the next "
                           "release. Publish a release vX.Y.Z first.")
    return Version(code=b + n, name=parsed.name, logging="on", base=base, n=n)


def on_main(sha, git):
    """Whether the commit is main's tip or one of its ancestors (T5)."""
    result = git("merge-base", "--is-ancestor", sha, "refs/remotes/origin/main")
    if result.returncode == 0:
        return True
    if result.returncode == 1:
        return False
    lines = (result.stderr or "").splitlines()
    raise VersionError(f"Could not check whether {sha[:7]} is on main: {lines[0] if lines else ''}")


def list_releases(api_url, repository, token, urlopen):
    """Every release of the repository, all pages of the releases API joined."""
    prefix = f"Could not list the releases of {repository}: "
    headers = {"Accept": "application/vnd.github+json", "Authorization": f"Bearer {token}",
               "X-GitHub-Api-Version": "2022-11-28", "User-Agent": "keltkey-play-release"}
    url = f"{api_url}/repos/{repository}/releases?per_page=100"
    releases = []
    pages = 0
    while url is not None:
        if pages == MAX_PAGES:
            raise VersionError(f"{prefix}more than {MAX_PAGES} pages.")
        # Only GitHub's API gets the token, and a list without the later pages, which hold the oldest releases,
        # could give a wrong base release or n.
        if not url.startswith(api_url.rstrip("/") + "/"):
            raise VersionError(f"{prefix}the next page is not on {api_url}.")
        try:
            with urlopen(urllib.request.Request(url, headers=headers), timeout=30) as response:
                status = response.status
                link = response.headers.get("Link")
                body = response.read()
        except urllib.error.HTTPError as error:
            raise VersionError(f"{prefix}HTTP {error.code}.") from None
        except urllib.error.URLError as error:
            raise VersionError(f"{prefix}{error.reason}.") from None
        except OSError as error:                    # a timeout while reading, among others
            raise VersionError(f"{prefix}{error}.") from None
        pages += 1
        if status != 200:
            raise VersionError(f"{prefix}HTTP {status}.")
        try:
            page = json.loads(body)
        except ValueError:
            page = None
        if not isinstance(page, list):
            raise VersionError(f"{prefix}the answer is not a list.")
        releases.extend(page)
        match = NEXT_PAGE.search(link or "")
        url = match.group(1) if match else None
    return releases


def summary(tag, sha, version):
    """The job summary. Every value has passed a pattern, so none needs escaping."""
    diagnostic = version.n is not None
    lines = [f"### Version of {tag}", "| | |", "|---|---|",
             f"| Kind | {'diagnostic build' if diagnostic else 'release from main'} |",
             f"| Commit | `{sha[:7]}` |",
             f"| versionName | `{version.name}` |",
             f"| versionCode | {version.code} |",
             f"| LOGGING | {version.logging} |"]
    if diagnostic:
        if version.base is None:
            lines.append("| Base release | none (0) |")
        else:
            lines.append(f"| Base release | `{version.base}` ({parse_tag(version.base).code}) |")
        lines.append(f"| Diagnostic build after it | {version.n} of at most {MAX_N} |")
    return "\n".join(lines) + "\n"


def escape_data(text):
    """Keeps a message one workflow command."""
    return text.replace("%", "%25").replace("\r", "%0D").replace("\n", "%0A")


def main(env, urlopen, git):
    try:
        with open(env["GITHUB_EVENT_PATH"], encoding="utf-8") as file:
            release = json.load(file)["release"]
        release_id, tag = release["id"], release["tag_name"]
        if isinstance(release_id, bool) or not isinstance(release_id, int) or not isinstance(tag, str):
            raise TypeError("the event payload's release.id is not a number or its release.tag_name not a string")
        sha = env["GITHUB_SHA"]
        repository = env["GITHUB_REPOSITORY"]
        parsed = parse_tag(tag)
        if parsed is None:
            raise VersionError(TAG_PROBLEM.format(tag))
        releases = []
        if parsed.kind == "release":
            if not on_main(sha, git):
                raise VersionError(f"{tag} points to {sha[:7]}, which is not on main. A release tag must be on main; "
                                   f"publish a new release with a new tag on main ({PROCEDURE}).")
        else:
            releases = list_releases(env["GITHUB_API_URL"], repository, env["GITHUB_TOKEN"], urlopen)
        version = compute(release_id, tag, releases, repository)
        # The output comes last, after every check and the summary, so a failed run never has one.
        with open(env["GITHUB_STEP_SUMMARY"], "a", encoding="utf-8") as file:
            file.write(summary(tag, sha, version))
        with open(env["GITHUB_OUTPUT"], "a", encoding="utf-8") as file:
            file.write(f"version-code={version.code}\nversion-name={version.name}\nlogging={version.logging}\n")
        return 0
    except VersionError as error:
        message = str(error)
    except Exception as error:                      # every other failure becomes one annotation too
        message = f"The version script failed: {error}"
        traceback.print_exc()
    print("::error::" + escape_data(message), flush=True)
    return 1


if __name__ == "__main__":
    sys.exit(main(os.environ, urllib.request.urlopen,
                  lambda *args: subprocess.run(["git", *args], capture_output=True, text=True)))
