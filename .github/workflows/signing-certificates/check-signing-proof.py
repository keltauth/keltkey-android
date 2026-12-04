#!/usr/bin/env python3
"""Proof of possession for app/signing-certificates/ (post-build-signing M18, M19, M23, T18, T19).

Usage: .github/workflows/signing-certificates/check-signing-proof.py BASE HEAD

Run from the repository root with HEAD checked out. For every folder of app/signing-certificates/ that the diff from
BASE to HEAD adds, changes or deletes, it derives the proof domain (the base app id without a final .dev, its labels
reversed, every "_" written as "-", cut to the registrable domain by the bundled Public Suffix List), reads the DNS
TXT record _keltkey-signing.<domain> and, only when that name has no TXT record,
https://<domain>/.well-known/keltkey-signing.txt, and passes the folder only when the published entries
<full app id>=<fingerprint> (or <full app id>=-) equal its resulting certificates.txt as a set.

It runs only at pull request time and is not a security boundary: a pull request runs its own version of this
script. The maintainer's review is the boundary (M19).

Writes the job summary (GITHUB_STEP_SUMMARY, else standard output) and one ::error:: line per failed folder.
Exit status: 0 every folder passed, 1 a folder failed, 2 usage. Python 3.8+ standard library and dig only.
"""

import os
import re
import ssl
import subprocess
import sys
import urllib.error
import urllib.request
from pathlib import Path

LISTS = "app/signing-certificates"
LIST_FILE = "certificates.txt"
PSL_FILE = "app/src/main/res/raw/public_suffix_list.dat"
TXT_PREFIX = "_keltkey-signing"
WELL_KNOWN = ".well-known/keltkey-signing.txt"
MAX_BYTES = 65536

APP_ID = r"[A-Za-z][A-Za-z0-9_]*(?:\.[A-Za-z][A-Za-z0-9_]*)+"
APP_ID_PATTERN = re.compile(APP_ID)
APP_ID_RULE = "two or more segments, each starting with a letter, only letters, digits and _."
RESERVED_RULE = "may not start with localhost.; those are the app ids of key-less builds."
LIST_LINE = re.compile(r"[0-9A-F]{2}(?::[0-9A-F]{2}){31}")
ENTRY = re.compile(r"(" + APP_ID + r")=(-|[0-9A-Fa-f]{2}(?::[0-9A-Fa-f]{2}){31})")
NO_CERTIFICATES = "-"


class CheckError(Exception):
    """A folder or a domain fails with this message."""


class PublicSuffixList:
    """The formal algorithm of PublicSuffixList.kt on the same file: normal, wildcard (*. as the whole leftmost label
    of a normal rule only) and exception rules, the implicit rule *, every rule label in its ASCII form (IDNA 2003, as
    java.net.IDN), a rule that does not convert skipped."""

    def __init__(self, text):
        self.rules = set()
        self.exceptions = set()
        self.skipped = []
        for line in text.splitlines():
            rule = line.strip().split(" ", 1)[0].split("\t", 1)[0]
            if not rule or rule.startswith("//"):
                continue
            exception = rule.startswith("!")
            labels = (rule[1:] if exception else rule).split(".")
            wildcards = [i for i, label in enumerate(labels) if "*" in label]
            readable = not wildcards or (not exception and wildcards == [0] and labels[0] == "*")
            ascii_rule = self._to_ascii(labels) if readable else None
            if ascii_rule is None:
                self.skipped.append(rule)
            elif exception:
                self.exceptions.add(ascii_rule)
            else:
                self.rules.add(ascii_rule)

    @staticmethod
    def _to_ascii(labels):
        converted = []
        for label in labels:
            if label == "*":
                converted.append(label)
                continue
            try:
                ascii_label = label.encode("idna").decode("ascii").lower()
            except UnicodeError:
                return None
            if not ascii_label:
                return None
            converted.append(ascii_label)
        return ".".join(converted)

    def is_public_suffix(self, name):
        """PublicSuffixList.isPublicSuffix for a lower-case ASCII name."""
        name = name.lower()
        suffix = name
        while suffix:
            if suffix in self.exceptions:
                return False
            suffix = suffix.partition(".")[2]
        parent = name.partition(".")[2]
        if not parent:
            return True
        return name in self.rules or "*." + parent in self.rules

    def registrable_domain(self, name):
        """The longest suffix of name that is a public suffix, plus one label; None when name itself is one."""
        labels = name.lower().split(".")
        for index in range(len(labels)):
            if self.is_public_suffix(".".join(labels[index:])):
                return ".".join(labels[index - 1:]) if index > 0 else None
        return None


def parse_list(path, text):
    """The fingerprints of a certificates.txt, with the line rules of the build (SigningCertificates.kt)."""
    seen = {}
    for number, raw in enumerate(text.split("\n"), start=1):
        line = raw.strip()
        if not line or line.startswith("#"):
            continue
        if not LIST_LINE.fullmatch(line):
            raise CheckError(f"{path} line {number} is not a SHA-256 fingerprint in Play Console format "
                             "(AA:BB:…, 32 bytes).")
        if line in seen:
            raise CheckError(f"{path} line {number} repeats line {seen[line]}.")
        seen[line] = number
    return set(seen)


def folder_problem(folder):
    if not APP_ID_PATTERN.fullmatch(folder):
        return f"{LISTS}/{folder} is not named after an app id: {APP_ID_RULE}"
    if folder.startswith("localhost."):
        return f"{LISTS}/{folder} is not named after an app id: it {RESERVED_RULE}"
    return None


def proof_name(folder):
    """The base app id and the name it gives: labels reversed and lower-cased, every "_" written as "-" (M23)."""
    base = folder[:-len(".dev")] if folder.endswith(".dev") and folder.count(".") >= 2 else folder
    return base, ".".join(reversed(base.lower().split("."))).replace("_", "-")


def resulting_list(root, folder):
    """The folder's fingerprints in the working tree; the empty set for a deleted folder."""
    path = root / LISTS / folder
    if not path.exists() and not path.is_symlink():
        return set()
    if not path.is_dir():
        raise CheckError(f"{LISTS}/{folder} must be a folder named after an app id, holding {LIST_FILE}.")
    file = path / LIST_FILE
    if not file.is_file():
        raise CheckError(f"{LISTS}/{folder}/{LIST_FILE} is missing.")
    try:
        text = file.read_text(encoding="utf-8")
    except (OSError, UnicodeError) as error:
        raise CheckError(f"{LISTS}/{folder}/{LIST_FILE} cannot be read ({error}).")
    return parse_list(f"{LISTS}/{folder}/{LIST_FILE}", text)


def txt_strings(rdata):
    """The character-strings of one TXT record as dig prints them: quoted, with \\", \\\\ and \\DDD escapes."""
    strings = []
    i = 0
    while i < len(rdata):
        if rdata[i].isspace():
            i += 1
            continue
        quoted = rdata[i] == '"'
        if quoted:
            i += 1
        value = bytearray()
        while i < len(rdata):
            c = rdata[i]
            if quoted and c == '"':
                i += 1
                break
            if not quoted and c.isspace():
                break
            if c == "\\" and i + 1 < len(rdata):
                if rdata[i + 1:i + 4].isdigit() and len(rdata[i + 1:i + 4]) == 3:
                    value.append(int(rdata[i + 1:i + 4]) & 0xFF)
                    i += 4
                    continue
                c = rdata[i + 1]
                i += 1
            value.extend(c.encode("utf-8"))
            i += 1
        strings.append(value.decode("utf-8", errors="replace"))
    return strings


def run_dig(name):
    """dig's exit status and output for the TXT records of name."""
    try:
        result = subprocess.run(
            ["dig", "+noall", "+comments", "+answer", "+time=5", "+tries=2", "-t", "TXT", name],
            stdout=subprocess.PIPE, stderr=subprocess.STDOUT, universal_newlines=True, timeout=60)
    except (OSError, subprocess.TimeoutExpired) as error:
        return 127, str(error)
    return result.returncode, result.stdout


class _NoRedirect(urllib.request.HTTPRedirectHandler):
    def redirect_request(self, req, fp, code, msg, headers, newurl):
        return None


def fetch_https(url):
    """The HTTP status and up to MAX_BYTES + 1 bytes of the body; no redirect followed, the certificate checked."""
    opener = urllib.request.build_opener(_NoRedirect, urllib.request.HTTPSHandler(context=ssl.create_default_context()))
    try:
        with opener.open(url, timeout=20) as response:
            return response.status, response.read(MAX_BYTES + 1)
    except urllib.error.HTTPError as error:
        return error.code, b""


def dns_entries(domain, dig):
    """The entries of the TXT records at _keltkey-signing.<domain>, or None when that name has no TXT record."""
    name = f"{TXT_PREFIX}.{domain}"
    status, output = dig(name)
    header = re.search(r"status: ([A-Z]+)", output or "")
    code = header.group(1) if header else None
    if status != 0 or code not in ("NOERROR", "NXDOMAIN"):
        reason = code or f"dig exit status {status}"
        raise CheckError(f"The DNS lookup of {name} failed ({reason}); run the check again.")
    if code == "NXDOMAIN":
        return None
    entries = []
    found = False
    for line in output.splitlines():
        if not line.strip() or line.lstrip().startswith(";"):
            continue
        parts = line.split(None, 4)
        if len(parts) == 5 and parts[3].upper() == "TXT":
            found = True
            entries.extend(s.strip() for s in txt_strings(parts[4]) if s.strip())
    return entries if found else None


def file_entries(domain, fetch):
    """The entries of https://<domain>/.well-known/keltkey-signing.txt, or None for 404 and 410."""
    url = f"https://{domain}/{WELL_KNOWN}"

    def unreadable(reason):
        return CheckError(f"{url} cannot be read ({reason}), and there is no TXT record at {TXT_PREFIX}.{domain}.")

    try:
        status, body = fetch(url)
    except Exception as error:  # TLS, connection, timeout: every one is "cannot be read"
        raise unreadable(str(error) or type(error).__name__)
    if status in (404, 410):
        return None
    if 300 <= status < 400:
        raise unreadable(f"redirect, HTTP {status}")
    if status != 200:
        raise unreadable(f"HTTP {status}")
    if len(body) > MAX_BYTES:
        raise unreadable(f"more than {MAX_BYTES} bytes")
    try:
        text = body.decode("utf-8")
    except UnicodeDecodeError:
        raise unreadable("not UTF-8")
    return [line.strip() for line in text.splitlines() if line.strip() and not line.strip().startswith("#")]


def published(source, entries):
    """Full app id -> set of uppercase fingerprints, or NO_CERTIFICATES for <id>=-."""
    mapping = {}
    for entry in entries:
        match = ENTRY.fullmatch(entry)
        if not match:
            raise CheckError(f"{source} holds an entry that is not <app id>=<fingerprint> or <app id>=-: {entry}")
        app_id, value = match.group(1), match.group(2)
        current = mapping.setdefault(app_id, set())
        current.add(NO_CERTIFICATES if value == NO_CERTIFICATES else value.upper())
    result = {}
    for app_id, values in mapping.items():
        if NO_CERTIFICATES in values and len(values) > 1:
            raise CheckError(f"{source} has both {app_id}=- and fingerprints for {app_id}.")
        result[app_id] = NO_CERTIFICATES if NO_CERTIFICATES in values else values
    return result


def compare(folder, listed, source, mapping):
    """None when the published entries for folder equal listed, else the reason."""
    if folder not in mapping:
        return (f"{source} has no entry for {folder}. Publish {folder}=<fingerprint> for every fingerprint of "
                f"{LISTS}/{folder}/{LIST_FILE}, or {folder}=- for an empty or deleted folder (see FORKING.md).")
    expected = mapping[folder]
    if expected == NO_CERTIFICATES:
        if listed:
            return (f"{source} says {folder} has no certificates, but {LISTS}/{folder}/{LIST_FILE} lists "
                    f"{len(listed)}.")
        return None
    if expected != listed:
        only_published = ", ".join(sorted(expected - listed)) or "none"
        only_listed = ", ".join(sorted(listed - expected)) or "none"
        return (f"{LISTS}/{folder}/{LIST_FILE} does not equal the set {source} publishes for {folder}: "
                f"only published: {only_published}; only listed: {only_listed}.")
    return None


def git(root, *args):
    return subprocess.run(["git", *args], cwd=root, stdout=subprocess.PIPE, stderr=subprocess.PIPE,
                          universal_newlines=True, check=True).stdout


def changed_folders(root, base, head):
    """The folders of app/signing-certificates/ the diff touches, without names starting with ".", sorted."""
    names = git(root, "diff", "--name-only", "--no-renames", base, head, "--", LISTS + "/").splitlines()
    folders = set()
    for path in names:
        parts = path.split("/")
        if len(parts) >= 3 and parts[2] and not parts[2].startswith("."):
            folders.add(parts[2])
    return sorted(folders)


def change_kind(root, base, head, folder):
    def present(rev):
        return bool(git(root, "ls-tree", "--name-only", rev, "--", f"{LISTS}/{folder}").strip())

    before, after = present(base), present(head)
    return "added" if not before else "deleted" if not after else "changed"


def cell(value):
    return str(value).replace("|", "\\|").replace("\n", " ")


def main(argv, dig=run_dig, fetch=fetch_https, root=None):
    root = Path.cwd() if root is None else Path(root)
    if len(argv) != 3:
        print(f"Usage: {argv[0] if argv else 'check-signing-proof.py'} BASE HEAD", file=sys.stderr)
        return 2
    base, head = argv[1], argv[2]
    folders = changed_folders(root, base, head)
    lines = ["### Proof of possession", ""]
    if not folders:
        lines.append(f"No folder under {LISTS} changed.")
        write_summary(lines)
        return 0
    psl = PublicSuffixList((root / PSL_FILE).read_text(encoding="utf-8"))
    sources = {}                                     # domain -> (source, mapping) or CheckError
    rows = []
    failures = 0
    for folder in folders:
        kind = change_kind(root, base, head, folder)
        domain = "—"
        source = "—"
        listed_count = "—"
        published_count = "—"
        try:
            problem = folder_problem(folder)
            if problem:
                raise CheckError(problem)
            listed = resulting_list(root, folder)
            listed_count = len(listed)
            base_id, name = proof_name(folder)
            domain = psl.registrable_domain(name)
            if domain is None:
                domain = "—"
                raise CheckError(f"{base_id} reversed is {name}, which is a public suffix; an app id needs a domain "
                                 "below one (see FORKING.md).")
            if domain not in sources:
                sources[domain] = read_sources(domain, dig, fetch)
            found = sources[domain]
            if isinstance(found, CheckError):
                raise found
            if found is None:
                raise CheckError(f"No proof for {folder}: there is no TXT record at {TXT_PREFIX}.{domain} and no "
                                 f"https://{domain}/{WELL_KNOWN} (see FORKING.md).")
            source, mapping = found
            value = mapping.get(folder)
            published_count = "—" if value is None else NO_CERTIFICATES if value == NO_CERTIFICATES else len(value)
            reason = compare(folder, listed, source, mapping)
            if reason:
                raise CheckError(reason)
            result = "✅"
        except CheckError as error:
            failures += 1
            result = str(error)
            print(f"::error::{folder}: {error}")
        rows.append((folder, kind, domain, source, listed_count, published_count, result))
    lines.append("| Folder | Change | Proof domain | Source | Listed | Published | Result |")
    lines.append("|---|---|---|---|---|---|---|")
    lines.extend("| " + " | ".join(cell(value) for value in row) + " |" for row in rows)
    write_summary(lines)
    return 1 if failures else 0


def read_sources(domain, dig, fetch):
    """(source, mapping) of the domain's proof, None when it publishes none, or the CheckError of a failed read."""
    try:
        entries = dns_entries(domain, dig)
        if entries is not None:
            source = f"the TXT record {TXT_PREFIX}.{domain}"
        else:
            entries = file_entries(domain, fetch)
            if entries is None:
                return None
            source = f"https://{domain}/{WELL_KNOWN}"
        return source, published(source, entries)
    except CheckError as error:
        return error


def write_summary(lines):
    text = "\n".join(lines) + "\n"
    summary = os.environ.get("GITHUB_STEP_SUMMARY")
    if summary:
        with open(summary, "a", encoding="utf-8") as out:
            out.write(text)
    else:
        sys.stdout.write(text)


if __name__ == "__main__":
    sys.exit(main(sys.argv))
