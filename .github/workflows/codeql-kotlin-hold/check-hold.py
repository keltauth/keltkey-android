#!/usr/bin/env python3
"""Checks whether the Kotlin hold in .github/dependabot.yml can be lifted (codeql-kotlin-hold M2, T1-T3).

The hold is the ignore rule of the gradle entry for org.jetbrains.kotlin.plugin.compose with `versions: [">= X.Y.Z"]`
(M1). The check reads the codeql-action commit pinned in .github/workflows/codeql.yml, that commit's CLI version
(src/defaults.json of github/codeql-action) and that CLI's Kotlin versions (java/kotlin-extractor/versions.bzl of
github/codeql at the tag codeql-cli/v‹version›). codeql.yml is read from the checked-out commit, so the commit
pinned at run time counts, also after a Dependabot update; a newer, unpinned codeql-action never does (M3). When one of them is X.Y.Z or later, it opens one issue, unless an
open issue with the same title exists. Without a hold it does nothing.

Run from the repository root, with GH_TOKEN and GITHUB_REPOSITORY set (GITHUB_STEP_SUMMARY optional):
python3 .github/workflows/codeql-kotlin-hold/check-hold.py
Exits 0 when the check ran, 1 when an input is missing or malformed or a GitHub call failed.
"""

import json
import os
import re
import subprocess
import sys
from pathlib import Path

DEPENDENCY = "org.jetbrains.kotlin.plugin.compose"
HOLD = re.compile(
    r'^\s*-\s*dependency-name:\s*["\']?' + re.escape(DEPENDENCY) + r'["\']?\s*\n'
    r'\s*versions:\s*\[\s*["\']>=\s*(\d+\.\d+\.\d+)["\']\s*\]\s*$',
    re.MULTILINE,
)
ACTION = re.compile(r"github/codeql-action/[a-z-]+@([0-9a-f]{40})\b")


class CheckError(Exception):
    pass


def gh(*args):
    """Runs `gh api ARGS` and returns its standard output."""
    result = subprocess.run(["gh", "api", *args], capture_output=True, text=True)
    if result.returncode != 0:
        message = " ".join(result.stderr.split()) or f"gh exited with {result.returncode}"
        raise CheckError(f"gh api {args[-1] if args else ''} failed: {message}")
    return result.stdout


def raw(call, repo, path, ref):
    return call("-H", "Accept: application/vnd.github.raw", f"repos/{repo}/contents/{path}?ref={ref}")


def version_tuple(text):
    """2.5.0 and 2.5.0-Beta1 both give (2, 5, 0): the tag is ignored, as CodeQL's versions.bzl does."""
    return tuple(int(part) for part in text.partition("-")[0].split("."))


def read_hold(dependabot_text):
    found = HOLD.findall(dependabot_text)
    if len(found) > 1:
        raise CheckError(f".github/dependabot.yml holds {DEPENDENCY} more than once.")
    return found[0] if found else None


def read_pinned_sha(codeql_text):
    shas = set(ACTION.findall(codeql_text))
    if len(shas) != 1:
        raise CheckError(f".github/workflows/codeql.yml pins {len(shas)} different codeql-action commits, not one.")
    return shas.pop()


def read_cli_version(defaults_text):
    try:
        version = json.loads(defaults_text)["cliVersion"]
    except (ValueError, KeyError, TypeError) as error:
        raise CheckError(f"src/defaults.json has no cliVersion: {error}") from None
    if not isinstance(version, str) or not re.fullmatch(r"\d+\.\d+\.\d+", version):
        raise CheckError(f"src/defaults.json has a malformed cliVersion: {version!r}")
    return version


def read_kotlin_versions(versions_text):
    block = re.search(r"^VERSIONS\s*=\s*\[(.*?)\]", versions_text, re.MULTILINE | re.DOTALL)
    versions = re.findall(r'"(\d+\.\d+\.\d+(?:-[A-Za-z0-9]+)?)"', block.group(1)) if block else []
    if not versions:
        raise CheckError("java/kotlin-extractor/versions.bzl lists no Kotlin version.")
    return versions


def find_issue(issues_text, title):
    pages = json.loads(issues_text)
    issues = [issue for page in pages for issue in page] if pages and isinstance(pages[0], list) else pages
    for issue in issues:
        if "pull_request" not in issue and issue.get("title") == title:
            return issue["html_url"]
    return None


def issue_body(hold, cli, sha):
    return (
        f"CodeQL CLI {cli}, the bundle of the codeql-action commit `{sha}` pinned in `.github/workflows/codeql.yml`, "
        f"supports Kotlin {hold} (`java/kotlin-extractor/versions.bzl` at `codeql-cli/v{cli}`).\n\n"
        "**Next steps** (spec codeql-kotlin-hold), in one pull request:\n\n"
        f"1. Remove the `ignore` rule for `{DEPENDENCY}` (`versions: [\">= {hold}\"]`) from the gradle entry of "
        "`.github/dependabot.yml`.\n"
        "2. Remove the workflow `.github/workflows/codeql-kotlin-hold.yml`, its folder "
        "`.github/workflows/codeql-kotlin-hold/`, the job `codeql-kotlin-hold` of `tests.yml` and its block in "
        "`.github/workflows/tests/changes.sh`.\n\n"
        "Dependabot then proposes the newer Kotlin; its deps-verify pull request must pass *Analyze (java-kotlin)* of "
        "`codeql.yml`. Close this issue after the merge.\n\n"
        "Opened by the workflow `codeql-kotlin-hold.yml`."
    )


def summary(line):
    path = os.environ.get("GITHUB_STEP_SUMMARY")
    if path:
        with open(path, "a", encoding="utf-8") as handle:
            handle.write(line + "\n")


def run(root, repository, call=gh):
    """Returns the issue's URL when the hold can be lifted, else None."""
    hold = read_hold((root / ".github/dependabot.yml").read_text(encoding="utf-8"))
    if hold is None:
        message = f"No Kotlin hold in .github/dependabot.yml ({DEPENDENCY}); nothing to check."
        print(f"::notice::{message}")
        summary(message)
        return None
    sha = read_pinned_sha((root / ".github/workflows/codeql.yml").read_text(encoding="utf-8"))
    cli = read_cli_version(raw(call, "github/codeql-action", "src/defaults.json", sha))
    versions = read_kotlin_versions(raw(call, "github/codeql", "java/kotlin-extractor/versions.bzl", f"codeql-cli/v{cli}"))
    newest = max(versions, key=version_tuple)
    if version_tuple(newest) < version_tuple(hold):
        message = (f"CodeQL CLI {cli} (codeql-action {sha[:12]}) supports Kotlin up to {newest}; "
                   f"the hold of Kotlin {hold} and later stays.")
        print(f"::notice::{message}")
        summary(message)
        return None
    title = f"CodeQL supports Kotlin {hold}: lift the Dependabot hold"
    url = find_issue(call("--paginate", "--slurp", f"repos/{repository}/issues?state=open&per_page=100"), title)
    if url is None:
        url = call("--method", "POST", f"repos/{repository}/issues", "-f", f"title={title}",
                   "-f", f"body={issue_body(hold, cli, sha)}", "--jq", ".html_url").strip()
        message = f"CodeQL CLI {cli} supports Kotlin {newest}: the hold can be lifted. Opened {url}"
    else:
        message = f"CodeQL CLI {cli} supports Kotlin {newest}: the hold can be lifted. The issue is open: {url}"
    print(f"::warning::{message}")
    summary(message)
    return url


def main():
    repository = os.environ.get("GITHUB_REPOSITORY", "")
    if not repository:
        print("::error::GITHUB_REPOSITORY is not set.")
        return 1
    try:
        run(Path.cwd(), repository)
    except (CheckError, OSError, ValueError) as error:
        print(f"::error::{' '.join(str(error).split())}")
        return 1
    return 0


if __name__ == "__main__":
    sys.exit(main())
