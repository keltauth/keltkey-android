#!/usr/bin/env python3
"""Tests .github/workflows/signing-certificates/check-signing-proof.py (post-build-signing T20, design §10.4) with
stub dig and HTTPS functions, the fixed test list test-public-suffix-list.dat next to this file and temporary git
repositories. Run from anywhere:
python3 .github/workflows/signing-certificates/check-signing-proof-test.py
"""

import contextlib
import importlib.util
import io
import os
import shutil
import subprocess
import sys
import tempfile
import unittest
from pathlib import Path

sys.dont_write_bytecode = True                  # no __pycache__ next to the scripts when run by hand
HERE = Path(__file__).resolve().parent
TEST_LIST = HERE / "test-public-suffix-list.dat"
SPEC = importlib.util.spec_from_file_location("check_signing_proof", HERE / "check-signing-proof.py")
proof = importlib.util.module_from_spec(SPEC)
SPEC.loader.exec_module(proof)

A = "19:DB:C6:2D:88:8A:C7:A2:FE:DD:DF:D7:9B:5E:78:BC:89:79:03:E2:E6:C5:A8:4D:AB:2D:5D:44:7E:07:78:6A"
B = "2A:56:D0:7E:00:11:22:33:44:55:66:77:88:99:AA:BB:CC:DD:EE:FF:00:11:22:33:44:55:66:77:88:99:AA:BB"
HEADER = "# list\n"


def dig_reply(*records, status="NOERROR", name="_keltkey-signing.keltkey.app.", rtype="TXT"):
    """dig +noall +comments +answer output: each record is a list of character-strings, quoted as dig quotes them."""
    lines = [";; Got answer:", f";; ->>HEADER<<- opcode: QUERY, status: {status}, id: 4711",
             f";; flags: qr rd ra; QUERY: 1, ANSWER: {len(records)}, AUTHORITY: 0, ADDITIONAL: 1", "",
             ";; OPT PSEUDOSECTION:", "; EDNS: version: 0, flags:; udp: 1232", ";; ANSWER SECTION:"]
    for record in records:
        lines.append(f"{name}\t300\tIN\t{rtype}\t" + " ".join('"' + s + '"' for s in record))
    return "\n".join(lines) + "\n"


class Stubs:
    """Records every query; answers from fixed values."""

    def __init__(self, dig=(0, dig_reply(status="NXDOMAIN")), fetch=(404, b"")):
        self.dig_answer = dig
        self.fetch_answer = fetch
        self.dig_names = []
        self.fetch_urls = []

    def dig(self, name):
        self.dig_names.append(name)
        return self.dig_answer

    def fetch(self, url):
        self.fetch_urls.append(url)
        if isinstance(self.fetch_answer, Exception):
            raise self.fetch_answer
        return self.fetch_answer


class Repository:
    """A git repository with a base and a head commit of app/signing-certificates/ and the test list at the check's
    list path."""

    def __init__(self, base, head):
        self.root = Path(tempfile.mkdtemp())
        psl = self.root / proof.PSL_FILE
        psl.parent.mkdir(parents=True)
        shutil.copy(TEST_LIST, psl)
        self.git("init", "-q")
        self.write(base)
        self.git("add", "-A")
        self.git("commit", "-q", "--allow-empty", "-m", "base")
        shutil.rmtree(self.root / proof.LISTS, ignore_errors=True)
        self.write(head)
        self.git("add", "-A")
        self.git("commit", "-q", "--allow-empty", "-m", "head")

    def git(self, *args):
        env = dict(os.environ, GIT_AUTHOR_NAME="t", GIT_AUTHOR_EMAIL="t@example.org", GIT_COMMITTER_NAME="t",
                   GIT_COMMITTER_EMAIL="t@example.org", GIT_CONFIG_GLOBAL=os.devnull, GIT_CONFIG_SYSTEM=os.devnull)
        subprocess.run(["git", *args], cwd=self.root, env=env, check=True)

    def write(self, files):
        for path, text in files.items():
            file = self.root / proof.LISTS / path
            file.parent.mkdir(parents=True, exist_ok=True)
            file.write_text(text, encoding="utf-8")

    def run(self, stubs):
        summary = self.root / "summary.md"
        out = io.StringIO()
        old = os.environ.get("GITHUB_STEP_SUMMARY")
        os.environ["GITHUB_STEP_SUMMARY"] = str(summary)
        try:
            with contextlib.redirect_stdout(out):
                status = proof.main(["check", "HEAD~1", "HEAD"], dig=stubs.dig, fetch=stubs.fetch, root=self.root)
        finally:
            if old is None:
                del os.environ["GITHUB_STEP_SUMMARY"]
            else:
                os.environ["GITHUB_STEP_SUMMARY"] = old
        return status, out.getvalue(), summary.read_text(encoding="utf-8")

    def close(self):
        shutil.rmtree(self.root)


class ProofTest(unittest.TestCase):

    def check(self, base, head, stubs):
        repository = Repository(base, head)
        try:
            return repository.run(stubs)
        finally:
            repository.close()

    def dev_added(self, stubs, listed=(A,)):
        text = HEADER + "".join(f"{f}\n" for f in listed)
        return self.check({}, {"app.keltkey.dev/certificates.txt": text}, stubs)

    # --- DNS ---

    def test_txt_equal_two_strings_in_one_record(self):
        stubs = Stubs(dig=(0, dig_reply([f"app.keltkey.dev={A}", "app.keltkey=-"])))
        status, out, summary = self.dev_added(stubs)
        self.assertEqual(0, status, out)
        self.assertEqual(["_keltkey-signing.keltkey.app"], stubs.dig_names)
        self.assertEqual([], stubs.fetch_urls)
        self.assertIn("| app.keltkey.dev | added | keltkey.app | the TXT record _keltkey-signing.keltkey.app | 1 | 1 | ✅ |",
                      summary)

    def test_txt_equal_two_records_and_another_app_id(self):
        stubs = Stubs(dig=(0, dig_reply([f"app.keltkey.dev={A}"], [f"app.keltkey.dev={B}"], [f"other.id={A}"])))
        status, out, _ = self.dev_added(stubs, listed=(A, B))
        self.assertEqual(0, status, out)

    def test_txt_missing_fingerprint(self):
        stubs = Stubs(dig=(0, dig_reply([f"app.keltkey.dev={A}"])))
        status, out, _ = self.dev_added(stubs, listed=(A, B))
        self.assertEqual(1, status)
        self.assertIn(f"only published: none; only listed: {B}.", out)

    def test_txt_extra_fingerprint(self):
        stubs = Stubs(dig=(0, dig_reply([f"app.keltkey.dev={A}", f"app.keltkey.dev={B}"])))
        status, out, _ = self.dev_added(stubs)
        self.assertEqual(1, status)
        self.assertIn("app/signing-certificates/app.keltkey.dev/certificates.txt does not equal the set the TXT "
                      f"record _keltkey-signing.keltkey.app publishes for app.keltkey.dev: only published: {B}; "
                      "only listed: none.", out)

    def test_lowercase_fingerprint_accepted(self):
        stubs = Stubs(dig=(0, dig_reply([f"app.keltkey.dev={A.lower()}"])))
        status, out, _ = self.dev_added(stubs)
        self.assertEqual(0, status, out)

    def test_txt_without_entry_for_the_folder_never_reads_the_file(self):
        stubs = Stubs(dig=(0, dig_reply(["app.keltkey=-"])), fetch=(200, f"app.keltkey.dev={A}\n".encode()))
        status, out, _ = self.dev_added(stubs)
        self.assertEqual(1, status)
        self.assertEqual([], stubs.fetch_urls)
        self.assertIn("the TXT record _keltkey-signing.keltkey.app has no entry for app.keltkey.dev. Publish "
                      "app.keltkey.dev=<fingerprint> for every fingerprint of "
                      "app/signing-certificates/app.keltkey.dev/certificates.txt, or app.keltkey.dev=- for an empty "
                      "or deleted folder (see FORKING.md).", out)

    def test_explicit_none_for_an_empty_list(self):
        stubs = Stubs(dig=(0, dig_reply(["app.keltkey=-"])))
        status, out, summary = self.check({}, {"app.keltkey/certificates.txt": HEADER}, stubs)
        self.assertEqual(0, status, out)
        self.assertIn("| app.keltkey | added | keltkey.app | the TXT record _keltkey-signing.keltkey.app | 0 | - | ✅ |",
                      summary)

    def test_explicit_none_for_a_deleted_folder(self):
        stubs = Stubs(dig=(0, dig_reply(["app.keltkey.dev=-"])))
        status, out, summary = self.check({"app.keltkey.dev/certificates.txt": A + "\n"}, {}, stubs)
        self.assertEqual(0, status, out)
        self.assertIn("| app.keltkey.dev | deleted |", summary)

    def test_deleted_folder_with_published_fingerprints_fails(self):
        stubs = Stubs(dig=(0, dig_reply([f"app.keltkey.dev={A}"])))
        status, out, _ = self.check({"app.keltkey.dev/certificates.txt": A + "\n"}, {}, stubs)
        self.assertEqual(1, status)
        self.assertIn("only published: " + A, out)

    def test_explicit_none_with_listed_fingerprints_fails(self):
        stubs = Stubs(dig=(0, dig_reply(["app.keltkey.dev=-"])))
        status, out, _ = self.dev_added(stubs)
        self.assertEqual(1, status)
        self.assertIn("the TXT record _keltkey-signing.keltkey.app says app.keltkey.dev has no certificates, but "
                      "app/signing-certificates/app.keltkey.dev/certificates.txt lists 1.", out)

    def test_explicit_none_together_with_a_fingerprint_fails(self):
        stubs = Stubs(dig=(0, dig_reply(["app.keltkey.dev=-", f"app.keltkey.dev={A}"])))
        status, out, _ = self.dev_added(stubs)
        self.assertEqual(1, status)
        self.assertIn("the TXT record _keltkey-signing.keltkey.app has both app.keltkey.dev=- and fingerprints for "
                      "app.keltkey.dev.", out)

    def test_malformed_entry_fails_the_source(self):
        stubs = Stubs(dig=(0, dig_reply([f"app.keltkey.dev={A}", "app.keltkey.dev = AA:BB"])))
        status, out, _ = self.dev_added(stubs)
        self.assertEqual(1, status)
        self.assertIn("the TXT record _keltkey-signing.keltkey.app holds an entry that is not <app id>=<fingerprint> "
                      "or <app id>=-: app.keltkey.dev = AA:BB", out)

    def test_servfail(self):
        status, out, _ = self.dev_added(Stubs(dig=(0, dig_reply(status="SERVFAIL"))))
        self.assertEqual(1, status)
        self.assertIn("The DNS lookup of _keltkey-signing.keltkey.app failed (SERVFAIL); run the check again.", out)

    def test_dig_exit_status_9(self):
        status, out, _ = self.dev_added(Stubs(dig=(9, ";; communications error: timed out\n")))
        self.assertEqual(1, status)
        self.assertIn("failed (dig exit status 9); run the check again.", out)

    # --- The file ---

    def test_nxdomain_and_the_file_equal(self):
        stubs = Stubs(fetch=(200, f"# proof\n\napp.keltkey.dev={A}\n  app.keltkey=-  \n".encode()))
        status, out, summary = self.dev_added(stubs)
        self.assertEqual(0, status, out)
        self.assertEqual(["https://keltkey.app/.well-known/keltkey-signing.txt"], stubs.fetch_urls)
        self.assertIn("| https://keltkey.app/.well-known/keltkey-signing.txt | 1 | 1 | ✅ |", summary)

    def test_noerror_without_answer_and_the_file_equal(self):
        stubs = Stubs(dig=(0, dig_reply()), fetch=(200, f"app.keltkey.dev={A}\n".encode()))
        status, out, _ = self.dev_added(stubs)
        self.assertEqual(0, status, out)

    def test_cname_only_reads_the_file(self):
        stubs = Stubs(dig=(0, dig_reply(["x"], rtype="CNAME")), fetch=(200, f"app.keltkey.dev={A}\n".encode()))
        status, out, _ = self.dev_added(stubs)
        self.assertEqual(0, status, out)

    def test_no_txt_record_and_no_file(self):
        status, out, _ = self.dev_added(Stubs(fetch=(404, b"")))
        self.assertEqual(1, status)
        self.assertIn("No proof for app.keltkey.dev: there is no TXT record at _keltkey-signing.keltkey.app and no "
                      "https://keltkey.app/.well-known/keltkey-signing.txt (see FORKING.md).", out)

    def unreadable(self, fetch, reason):
        status, out, _ = self.dev_added(Stubs(fetch=fetch))
        self.assertEqual(1, status)
        self.assertIn(f"https://keltkey.app/.well-known/keltkey-signing.txt cannot be read ({reason}), and there is "
                      "no TXT record at _keltkey-signing.keltkey.app.", out)

    def test_file_500(self):
        self.unreadable((500, b""), "HTTP 500")

    def test_file_redirect(self):
        self.unreadable((301, b""), "redirect, HTTP 301")

    def test_file_too_large(self):
        self.unreadable((200, b"#" * (proof.MAX_BYTES + 1)), "more than 65536 bytes")

    def test_file_not_utf8(self):
        self.unreadable((200, b"\xff\xfe"), "not UTF-8")

    def test_file_connection_error(self):
        self.unreadable(OSError("certificate verify failed"), "certificate verify failed")

    # --- dig's TXT strings ---

    def test_txt_string_escapes(self):
        self.assertEqual(['say "hi"', "back\\slash", "A65", "two", ""],
                         proof.txt_strings(r'"say \"hi\"" "back\\slash" "\06565" two ""'))

    # --- Folders and proof domains ---

    def test_folder_named_localhost_fails(self):
        status, out, _ = self.check({}, {"localhost.keltkey/certificates.txt": ""}, Stubs())
        self.assertEqual(1, status)
        self.assertIn("app/signing-certificates/localhost.keltkey is not named after an app id: it may not start "
                      "with localhost.", out)

    def test_public_suffix_has_no_domain(self):
        status, out, _ = self.check({}, {"io.github/certificates.txt": ""}, Stubs())
        self.assertEqual(1, status)
        self.assertIn("io.github reversed is github.io, which is a public suffix; an app id needs a domain below one "
                      "(see FORKING.md).", out)

    def test_underscore_names_the_hyphenated_domain(self):
        stubs = Stubs(dig=(0, dig_reply([f"com.my_site.keltkey.dev={A}"])))
        status, out, _ = self.check({}, {"com.my_site.keltkey.dev/certificates.txt": A + "\n"}, stubs)
        self.assertEqual(0, status, out)
        self.assertEqual(["_keltkey-signing.my-site.com"], stubs.dig_names)

    def test_malformed_list_fails(self):
        status, out, _ = self.check({}, {"app.keltkey.dev/certificates.txt": "AA:BB\n"}, Stubs())
        self.assertEqual(1, status)
        self.assertIn("app/signing-certificates/app.keltkey.dev/certificates.txt line 1 is not a SHA-256 fingerprint",
                      out)

    def test_folder_without_list_fails(self):
        status, out, _ = self.check({}, {"app.keltkey.dev/debug.txt": ""}, Stubs())
        self.assertEqual(1, status)
        self.assertIn("app/signing-certificates/app.keltkey.dev/certificates.txt is missing.", out)

    def test_changed_folders(self):
        repository = Repository(
            {"a.b/certificates.txt": "", "c.d/certificates.txt": "", "e.f/certificates.txt": "", ".keep": ""},
            {"a.b/certificates.txt": "", "c.d/certificates.txt": "# changed\n", "g.h/certificates.txt": "",
             ".DS_Store": "x"})
        try:
            root = repository.root
            self.assertEqual(["c.d", "e.f", "g.h"], proof.changed_folders(root, "HEAD~1", "HEAD"))
            self.assertEqual("changed", proof.change_kind(root, "HEAD~1", "HEAD", "c.d"))
            self.assertEqual("deleted", proof.change_kind(root, "HEAD~1", "HEAD", "e.f"))
            self.assertEqual("added", proof.change_kind(root, "HEAD~1", "HEAD", "g.h"))
        finally:
            repository.close()

    def test_no_changed_folder(self):
        status, out, summary = self.check({"a.b/certificates.txt": ""}, {"a.b/certificates.txt": ""}, Stubs())
        self.assertEqual(0, status, out)
        self.assertIn("No folder under app/signing-certificates changed.", summary)

    def test_usage(self):
        with contextlib.redirect_stderr(io.StringIO()):
            self.assertEqual(2, proof.main(["check"]))


class PublicSuffixListTest(unittest.TestCase):
    """The same results as PublicSuffixList.kt; the lists below are the ASCII lists of
    app/src/test/java/app/keltkey/verification/PublicSuffixListTest.kt and must stay in step with it. The test list
    holds the rules of these cases."""

    psl = proof.PublicSuffixList(TEST_LIST.read_text(encoding="utf-8"))

    def test_every_rule_of_the_test_list_is_read(self):
        self.assertEqual([], self.psl.skipped)

    def test_public_suffixes_of_the_test_list(self):
        for name in ["com", "COM", "co.uk", "github.io", "GitHub.IO", "blogspot.com", "test.ck", "c.kobe.jp",
                     "xn--55qx5d.cn", "example"]:
            self.assertTrue(self.psl.is_public_suffix(name), name)

    def test_registrable_names_of_the_test_list(self):
        for name in ["example.com", "login.example.com", "example.co.uk", "evil.github.io", "foo.blogspot.com",
                     "www.ck", "city.kobe.jp", "b.c.kobe.jp", "www.city.kobe.jp", "b.test.ck", "www.www.ck",
                     "xn--85x722f.xn--55qx5d.cn", "example.example"]:
            self.assertFalse(self.psl.is_public_suffix(name), name)

    def test_the_cases_of_test_psl_txt(self):
        cases = {
            "com": True, "example.com": False, "b.example.com": False, "a.b.example.com": False,
            "example": True, "example.example": False, "b.example.example": False,
            "biz": True, "domain.biz": False, "b.domain.biz": False,
            "uk.com": True, "example.uk.com": False, "b.example.uk.com": False, "test.ac": False,
            "mm": True, "c.mm": True, "b.c.mm": False, "a.b.c.mm": False,
            "jp": True, "test.jp": False, "www.test.jp": False, "ac.jp": True, "test.ac.jp": False,
            "kyoto.jp": True, "test.kyoto.jp": False, "ide.kyoto.jp": True, "b.ide.kyoto.jp": False,
            "a.b.ide.kyoto.jp": False, "c.kobe.jp": True, "b.c.kobe.jp": False, "a.b.c.kobe.jp": False,
            "city.kobe.jp": False, "www.city.kobe.jp": False,
            "ck": True, "test.ck": True, "b.test.ck": False, "a.b.test.ck": False, "www.ck": False,
            "www.www.ck": False,
            "us": True, "test.us": False, "www.test.us": False, "ak.us": True, "test.ak.us": False,
            "k12.ak.us": True, "test.k12.ak.us": False, "www.test.k12.ak.us": False,
            "xn--85x722f.com.cn": False, "xn--85x722f.xn--55qx5d.cn": False, "www.xn--85x722f.xn--55qx5d.cn": False,
            "shishi.xn--55qx5d.cn": False, "xn--55qx5d.cn": True,
            "xn--85x722f.xn--fiqs8s": False, "shishi.xn--fiqs8s": False, "xn--fiqs8s": True,
        }
        for name, expected in cases.items():
            self.assertEqual(expected, self.psl.is_public_suffix(name), name)

    def test_an_exception_beats_a_wildcard_and_a_longer_rule(self):
        psl = proof.PublicSuffixList("*.x\n!a.x\nb.a.x\n")
        self.assertTrue(psl.is_public_suffix("c.x"))
        self.assertFalse(psl.is_public_suffix("a.x"))
        self.assertFalse(psl.is_public_suffix("b.a.x"))

    def test_a_wildcard_elsewhere_and_a_wildcard_exception_are_skipped(self):
        self.assertEqual(["a.*.x", "!*.y", "*x.z"], proof.PublicSuffixList("a.*.x\n!*.y\n*x.z\nok.x\n").skipped)

    def test_a_unicode_rule_matches_its_a_label_form(self):
        psl = proof.PublicSuffixList("公司.cn\n*.ÖBB.at\n")
        self.assertTrue(psl.is_public_suffix("xn--55qx5d.cn"))
        self.assertTrue(psl.is_public_suffix("x.xn--bb-eka.at"))

    def test_registrable_domains(self):
        cases = {
            "keltkey.app": "keltkey.app", "keltkey.jane.github.io": "jane.github.io",
            "keltkey.example.co.uk": "example.co.uk", "github.io": None, "www.ck": "www.ck",
            "b.c.kobe.jp": "b.c.kobe.jp", "keltkey.my-site.com": "my-site.com",
            "keltkey.example.xn--55qx5d.cn": "example.xn--55qx5d.cn",
        }
        for name, expected in cases.items():
            self.assertEqual(expected, self.psl.registrable_domain(name), name)

    def test_proof_names(self):
        cases = {
            "app.keltkey": "keltkey.app", "app.keltkey.dev": "keltkey.app",
            "io.github.jane.keltkey": "jane.github.io", "uk.co.example.keltkey": "example.co.uk",
            "com.my_site.keltkey": "my-site.com", "cn.xn__55qx5d.example.keltkey": "example.xn--55qx5d.cn",
            "io.github": None,
        }
        for folder, expected in cases.items():
            self.assertEqual(expected, self.psl.registrable_domain(proof.proof_name(folder)[1]), folder)


if __name__ == "__main__":
    unittest.main()
