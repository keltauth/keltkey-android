#!/usr/bin/env python3
"""Tests .github/workflows/check-play-signing/check.py (check-play-signing T5-T8) with a fake HTTP function, a stub
`tofu` and temporary files; the real infra/play-signing/main.tf is checked against the script's constants. Run from
anywhere: python3 .github/workflows/check-play-signing/check-test.py
"""

import contextlib
import copy
import importlib.util
import io
import json
import os
import re
import stat
import subprocess
import sys
import tempfile
import unittest
import unittest.mock
from pathlib import Path

sys.dont_write_bytecode = True
HERE = Path(__file__).resolve().parent
ROOT = HERE.parents[2]
SPEC = importlib.util.spec_from_file_location("check_play_signing", HERE / "check.py")
check = importlib.util.module_from_spec(SPEC)
SPEC.loader.exec_module(check)

REPOSITORY = "keltauth/keltkey-android"
REPOSITORY_ID = "1476348927"
PROJECT = "keltkey-play-signing"
NUMBER = "123456789012"
BUCKET = "keltkey-play-signing-tfstate"
KEY_RING = f"projects/{PROJECT}/locations/europe/keyRings/play-signing"
KEY = f"{KEY_RING}/cryptoKeys/upload"
POOLS = f"projects/{NUMBER}/locations/global/workloadIdentityPools"
SIGNING_PROVIDER = f"{POOLS}/play-signing/providers/github-actions"
CHECK_PROVIDER = f"{POOLS}/github-check/providers/github-actions"
SIGNING_PRINCIPAL = f"principalSet://iam.googleapis.com/{POOLS}/play-signing/attribute.repository_id/{REPOSITORY_ID}"
CHECK_PRINCIPAL = f"principalSet://iam.googleapis.com/{POOLS}/github-check/attribute.repository_id/{REPOSITORY_ID}"
CHECKER_ROLE = f"projects/{PROJECT}/roles/playSigningChecker"
TOKEN = "ya29.secret-token-value"
PERSON = "user:owner@example.com"
REVIEWER = f"play-signing-reviewer@{PROJECT}.iam.gserviceaccount.com"
CHECKER = f"play-signing-checker@{PROJECT}.iam.gserviceaccount.com"
ORG = "123456789"
ORG_ROLE = f"organizations/{ORG}/roles/playSigningOrganizationChecker"
ALERT_EMAIL = "alerts@example.com"
TOKEN_CREATORS = '["user:owner@example.com"]'
OLD_ENVIRONMENT = "google" + "-play"  # the environment that play-signing replaces

ENV = {
    "GITHUB_REF": "refs/heads/main",
    "GITHUB_REPOSITORY": REPOSITORY,
    "GITHUB_REPOSITORY_ID": REPOSITORY_ID,
    "GITHUB_SHA": "0123456789abcdef0123456789abcdef01234567",
    "HSM_PROVIDER": SIGNING_PROVIDER,
    "CHECK_PROVIDER": CHECK_PROVIDER,
    "KEY_RING": KEY_RING,
    "KEY": "upload",
    "STATE_BUCKET": BUCKET,
    "ORGANIZATION": "123456789",
    "ORGANIZATION_DOMAIN": "example.com",
    "AUTH_OUTCOME": "success",
    "AUTH_TOKEN": TOKEN,
}

KMS = "https://cloudkms.googleapis.com/v1/"
CRM = "https://cloudresourcemanager.googleapis.com/v1/projects/"
IAM = "https://iam.googleapis.com/v1/"
ORGS = "https://cloudresourcemanager.googleapis.com/v1/organizations/"
ORG_POLICY = "https://orgpolicy.googleapis.com/v2/"
CONSTRAINTS = ["iam.disableServiceAccountKeyCreation", "iam.disableServiceAccountKeyUpload"]
ORG_POLICY_URLS = [f"{ORG_POLICY}projects/{NUMBER}/policies/{c}:getEffectivePolicy" for c in CONSTRAINTS]
ORG_IAM = ("POST", f"{ORGS}{ORG}:getIamPolicy")
ORG_ROLE_GET = ("GET", f"{IAM}{ORG_ROLE}")
LOGGING = "https://logging.googleapis.com/v2/"
SIGNATURE_BUCKET = ("GET", f"{LOGGING}projects/{PROJECT}/locations/global/buckets/upload-signatures")
SIGNATURE_SINK = ("GET", f"{LOGGING}projects/{PROJECT}/sinks/upload-signatures")
SINK_WRITER = f"serviceAccount:p{NUMBER}-424242@gcp-sa-logging.iam.gserviceaccount.com"


# The read permissions of playSigningChecker (design §4.3): the rule is this list, not a pattern of endings.
CHECKER_PERMISSIONS = {
    "resourcemanager.projects.get",
    "resourcemanager.projects.getIamPolicy",
    "serviceusage.services.get",
    "serviceusage.services.list",
    "storage.buckets.get",
    "storage.objects.get",
    "storage.objects.list",
    "cloudkms.keyRings.get",
    "cloudkms.keyRings.getIamPolicy",
    "cloudkms.cryptoKeys.get",
    "cloudkms.cryptoKeys.list",
    "cloudkms.cryptoKeys.getIamPolicy",
    "cloudkms.cryptoKeyVersions.list",
    "logging.buckets.get",
    "logging.sinks.get",
    "iam.roles.get",
    "iam.workloadIdentityPools.get",
    "iam.workloadIdentityPools.getAttestationRules",
    "iam.workloadIdentityPoolProviders.get",
    "iam.workloadIdentityPoolProviders.list",
    "iam.serviceAccounts.list",
    "monitoring.alertPolicies.get",
    "monitoring.notificationChannels.get",
    "iam.serviceAccounts.get",
    "iam.serviceAccounts.getIamPolicy",
    "iam.serviceAccountKeys.list",
}


def provider(name, pool, condition, mapping):
    return {
        "name": f"{POOLS}/{pool}/providers/{name}",
        "state": "ACTIVE",
        "attributeMapping": dict(mapping),
        "attributeCondition": condition,
        "oidc": {"issuerUri": check.ISSUER},
    }


def healthy():
    """The answers of a project that is set up as the configuration says."""
    signing_condition = check.SIGNING_CONDITION % (REPOSITORY_ID, REPOSITORY)
    check_condition = check.CHECK_CONDITION % (REPOSITORY_ID, REPOSITORY)
    return {
        ("GET", CRM + PROJECT): (200, {"projectNumber": NUMBER, "parent": {"type": "organization", "id": "123456789"}}),
        ("GET", f"https://storage.googleapis.com/storage/v1/b/{BUCKET}"): (200, {"location": "EU"}),
        ("GET", KMS + KEY): (
            200,
            {"purpose": "ASYMMETRIC_SIGN", "versionTemplate": {"protectionLevel": "HSM", "algorithm": check.ALGORITHM}},
        ),
        ("GET", f"{KMS}{KEY}/cryptoKeyVersions?view=FULL"): (
            200,
            {
                "cryptoKeyVersions": [
                    {
                        "name": f"{KEY}/cryptoKeyVersions/1",
                        "state": "ENABLED",
                        "protectionLevel": "HSM",
                        "algorithm": check.ALGORITHM,
                        "attestation": {"format": "CAVIUM_V2_COMPRESSED"},
                    }
                ]
            },
        ),
        ("GET", f"{KMS}{KEY_RING}/cryptoKeys"): (200, {"cryptoKeys": [{"name": KEY}]}),
        ("GET", f"{KMS}{KEY_RING}:getIamPolicy?options.requestedPolicyVersion=3"): (
            200,
            {"bindings": [{"role": f"projects/{PROJECT}/roles/playUploadSigner", "members": [SIGNING_PRINCIPAL]}]},
        ),
        ("GET", f"{KMS}{KEY}:getIamPolicy?options.requestedPolicyVersion=3"): (200, {"etag": "x"}),
        ("POST", f"{CRM}{PROJECT}:getIamPolicy"): (
            200,
            {
                "bindings": [
                    {"role": "roles/owner", "members": [PERSON]},
                    {
                        "role": "roles/cloudkms.serviceAgent",
                        "members": [f"serviceAccount:service-{NUMBER}@gcp-sa-cloudkms.iam.gserviceaccount.com"],
                    },
                    {"role": "roles/editor", "members": [f"serviceAccount:{NUMBER}@cloudservices.gserviceaccount.com"]},
                    {"role": CHECKER_ROLE, "members": [f"serviceAccount:{CHECKER}"]},
                    *[{"role": role, "members": [f"serviceAccount:{REVIEWER}"]} for role in check.REVIEWER_ROLES],
                    {
                        "role": "roles/monitoring.notificationServiceAgent",
                        "members": [f"serviceAccount:service-{NUMBER}@gcp-sa-monitoring-notification.iam.gserviceaccount.com"],
                    },
                    {"role": "roles/logging.serviceAgent", "members": [f"serviceAccount:service-{NUMBER}@gcp-sa-logging.iam.gserviceaccount.com"]},
                    *[{"role": role, "members": [SINK_WRITER]} for role in check.SINK_WRITER_ROLES],
                ],
                "auditConfigs": [
                    {
                        "service": "cloudkms.googleapis.com",
                        "auditLogConfigs": [{"logType": "DATA_READ"}, {"logType": "DATA_WRITE"}],
                    }
                ],
            },
        ),
        ("GET", f"{IAM}projects/{PROJECT}/serviceAccounts"): (200, {"accounts": [{"email": REVIEWER}, {"email": CHECKER}]}),
        ("GET", f"{IAM}projects/{PROJECT}/serviceAccounts/{REVIEWER}/keys?keyTypes=USER_MANAGED"): (200, {}),
        ("POST", f"{IAM}projects/{PROJECT}/serviceAccounts/{REVIEWER}:getIamPolicy"): (
            200,
            {"bindings": [{"role": check.TOKEN_CREATOR, "members": [PERSON]}]},
        ),
        ("GET", f"{IAM}projects/{PROJECT}/serviceAccounts/{CHECKER}/keys?keyTypes=USER_MANAGED"): (200, {}),
        ("POST", f"{IAM}projects/{PROJECT}/serviceAccounts/{CHECKER}:getIamPolicy"): (
            200,
            {"bindings": [{"role": check.WORKLOAD_IDENTITY_USER, "members": [CHECK_PRINCIPAL]}]},
        ),
        ORG_IAM: (
            200,
            {
                "bindings": [
                    {"role": check.ORGANIZATION_ADMIN, "members": [PERSON]},
                    *[{"role": role, "members": [f"serviceAccount:{REVIEWER}"]} for role in check.ORGANIZATION_REVIEWER_ROLES],
                    {"role": ORG_ROLE, "members": [f"serviceAccount:{CHECKER}"]},
                ]
            },
        ),
        **{("GET", url): (200, {"spec": {"rules": [{"enforce": True}]}}) for url in ORG_POLICY_URLS},
        ORG_ROLE_GET: (200, {"includedPermissions": list(check.ORGANIZATION_CHECKER_PERMISSIONS)}),
        ("GET", f"{IAM}{POOLS}/play-signing"): (200, {"state": "ACTIVE"}),
        ("GET", f"{IAM}{POOLS}/play-signing/providers"): (
            200,
            {"workloadIdentityPoolProviders": [provider("github-actions", "play-signing", signing_condition, check.SIGNING_MAPPING)]},
        ),
        ("GET", f"{IAM}{POOLS}/github-check"): (200, {"state": "ACTIVE"}),
        ("GET", f"{IAM}{POOLS}/github-check/providers"): (
            200,
            {"workloadIdentityPoolProviders": [provider("github-actions", "github-check", check_condition, check.CHECK_MAPPING)]},
        ),
        SIGNATURE_BUCKET: (200, {"retentionDays": 400, "locked": True, "lifecycleState": "ACTIVE"}),
        SIGNATURE_SINK: (
            200,
            {
                "destination": f"logging.googleapis.com/projects/{PROJECT}/locations/global/buckets/upload-signatures",
                "filter": check.SIGNATURE_LOG_FILTER % KEY,
            },
        ),
        ("POST", f"{KMS}{KEY}:testIamPermissions"): (200, {}),
        ("POST", f"{KMS}{KEY_RING}:testIamPermissions"): (200, {}),
        ("POST", f"{CRM}{PROJECT}:testIamPermissions"): (200, {}),
        ("POST", f"{IAM}projects/-/serviceAccounts/{REVIEWER}:testIamPermissions"): (200, {}),
        ("POST", f"{IAM}projects/-/serviceAccounts/{CHECKER}:testIamPermissions"): (200, {}),
    }


STUB = """\
#!/usr/bin/env python3
import json, os, sys
with open(os.environ["STUB_LOG"], "a") as log:
    log.write(json.dumps({"argv": sys.argv[1:], "cwd": os.getcwd(), "env": dict(os.environ)}) + "\\n")
command = sys.argv[1]
if command == "init":
    sys.exit(int(os.environ.get("STUB_INIT_EXIT", "0")))
if command == "plan":
    sys.stdout.write(os.environ.get("STUB_PLAN_STDOUT", ""))
    sys.stderr.write(os.environ.get("STUB_PLAN_STDERR", ""))
    sys.exit(int(os.environ.get("STUB_PLAN_EXIT", "0")))
if command == "show":
    sys.stdout.write(os.environ.get("STUB_SHOW_STDOUT", "{}"))
    sys.exit(int(os.environ.get("STUB_SHOW_EXIT", "0")))
sys.exit(99)
"""


def plan_json(*changes, outputs=None):
    return json.dumps(
        {
            "resource_changes": [{"address": a, "change": {"actions": actions}} for a, actions in changes],
            "output_changes": outputs or {},
        }
    )


class Case(unittest.TestCase):
    def setUp(self):
        self.tmp = tempfile.TemporaryDirectory()
        self.addCleanup(self.tmp.cleanup)
        tmp = Path(self.tmp.name)
        (tmp / "bin").mkdir()
        stub = tmp / "bin" / "tofu"
        stub.write_text(STUB)
        stub.chmod(stub.stat().st_mode | stat.S_IXUSR)
        self.summary = tmp / "summary.md"
        self.log = tmp / "tofu.log"
        self.answers = healthy()
        self.calls = []
        patches = {
            "PATH": f"{tmp / 'bin'}{os.pathsep}{os.environ['PATH']}",
            "GITHUB_STEP_SUMMARY": str(self.summary),
            "RUNNER_TEMP": str(tmp),
            "STUB_LOG": str(self.log),
            "TF_VAR_alert_email": ALERT_EMAIL,
            "TF_VAR_reviewer_token_creators": TOKEN_CREATORS,
        }
        env = unittest.mock.patch.dict(os.environ, patches)
        env.start()
        self.addCleanup(env.stop)
        http = unittest.mock.patch.object(check, "http", self.fake_http)
        http.start()
        self.addCleanup(http.stop)
        directory = unittest.mock.patch.object(check, "TERRAFORM_DIR", str(tmp))
        directory.start()
        self.addCleanup(directory.stop)

    def fake_http(self, method, url, token, body=None):
        self.calls.append((method, url, token, body))
        if (method, url) not in self.answers:
            return 404, {"error": {"message": "not found"}}
        status, data = self.answers[(method, url)]
        if isinstance(data, Exception):
            raise data
        return status, copy.deepcopy(data)

    def tofu_calls(self):
        if not self.log.exists():
            return []
        return [json.loads(line) for line in self.log.read_text().splitlines()]

    def run_main(self, command="check", **changes):
        env = {**ENV, **changes}
        self.summary.unlink(missing_ok=True)
        self.calls.clear()
        out, err = io.StringIO(), io.StringIO()
        with contextlib.redirect_stdout(out), contextlib.redirect_stderr(err):
            code = check.main(["check.py", command], env)
        return code, out.getvalue(), err.getvalue(), (self.summary.read_text() if self.summary.exists() else "")

    def row(self, summary, name):
        line = next(l for l in summary.splitlines() if l.startswith(f"| {name} |"))
        return line

    def assert_only_row_fails(self, summary, name, *texts):
        for row in check.ROWS:
            line = self.row(summary, row)
            self.assertEqual(row == name, "❌" in line, line)
        for text in texts:
            self.assertIn(text, self.row(summary, name))

    def put(self, method, url, data, status=200):
        self.answers[(method, url)] = (status, data)

    def body(self, method, url):
        return self.answers[(method, url)][1]


class SettingsTest(Case):
    def test_valid_settings_derive_the_values(self):
        values, problems = check.read_settings(ENV)
        self.assertEqual(problems, [])
        self.assertEqual(
            values,
            {
                "github_repository": REPOSITORY,
                "github_repository_id": REPOSITORY_ID,
                "project_number": NUMBER,
                "pool_id": "play-signing",
                "provider_id": "github-actions",
                "check_pool_id": "github-check",
                "check_provider_id": "github-actions",
                "project_id": PROJECT,
                "location": "europe",
                "key_ring": "play-signing",
                "key_ring_name": KEY_RING,
                "key": "upload",
                "state_bucket": BUCKET,
                "organization": "123456789",
                "organization_domain": "example.com",
            },
        )
        code, out, _, summary = self.run_main("settings")
        self.assertEqual(code, 0)
        self.assertNotIn("::error", out)

    def test_every_variable_missing(self):
        for name, (variable, _, _) in check.VARIABLES.items():
            code, out, _, summary = self.run_main("settings", **{name: ""})
            self.assertEqual(code, 1, name)
            self.assertIn(f"The repository variable {variable} is not set.", out)
            self.assertIn("The check is optional; to use it, set it as TECHNICAL.md, Checking the Google Cloud setup, says.", summary)
            self.assertEqual(out.count("::error::"), 1)
            self.assertEqual(self.tofu_calls(), [])
            self.summary.unlink(missing_ok=True)

    def test_every_variable_malformed(self):
        for name, (variable, what, output) in check.VARIABLES.items():
            code, out, _, _ = self.run_main("settings", **{name: "not valid!"})
            self.assertEqual(code, 1, name)
            self.assertIn(f"The repository variable {variable} is not {what}: not valid!. Set it to the output {output} of the configuration.", out)

    def test_malformed_repository_and_id(self):
        code, out, _, _ = self.run_main("settings", GITHUB_REPOSITORY="nonsense", GITHUB_REPOSITORY_ID="12a")
        self.assertEqual(code, 1)
        self.assertIn("GITHUB_REPOSITORY is not owner/name: nonsense.", out)
        self.assertIn("GITHUB_REPOSITORY_ID is not a number: 12a.", out)

    def test_ref_not_main(self):
        code, out, _, summary = self.run_main("settings", GITHUB_REF="refs/heads/other", HSM_PROVIDER="")
        self.assertEqual(code, 1)
        self.assertIn(
            "::error::Start check-play-signing on main: Google accepts the check's token only from main, and this run is on refs/heads/other.",
            out,
        )
        self.assertNotIn("PLAY_UPLOAD_HSM_PROVIDER", out)

    def test_check_provider_in_the_signing_pool_or_another_project(self):
        for value in (SIGNING_PROVIDER.replace("providers/github-actions", "providers/other-one"), CHECK_PROVIDER.replace(NUMBER, "999")):
            code, out, _, _ = self.run_main("settings", CHECK_PROVIDER=value)
            self.assertEqual(code, 1)
            self.assertIn("PLAY_SIGNING_CHECK_PROVIDER must name the check pool's provider (output check_workload_identity_provider), in the project of PLAY_UPLOAD_HSM_PROVIDER.", out)

    def test_check_re_validates_and_does_not_call_google(self):
        code, out, _, _ = self.run_main("check", KEY="")
        self.assertEqual(code, 1)
        self.assertEqual(self.calls, [])
        self.assertEqual(self.tofu_calls(), [])


class PlanTest(Case):
    def test_exit_0_passes_with_the_right_arguments(self):
        code, out, err, summary = self.run_main()
        self.assertEqual(code, 0, out + err)
        calls = self.tofu_calls()
        self.assertEqual([c["argv"][0] for c in calls], ["init", "plan"])
        init, plan = calls[0]["argv"], calls[1]["argv"]
        self.assertIn("-lockfile=readonly", init)
        self.assertIn(f"-backend-config=bucket={BUCKET}", init)
        self.assertIn("-lock=false", plan)
        self.assertIn("-detailed-exitcode", plan)
        for call in calls:
            self.assertNotIn(TOKEN, json.dumps(call["argv"]))
            self.assertNotIn("AUTH_TOKEN", call["env"])
            self.assertEqual(call["env"]["TF_IN_AUTOMATION"], "1")
            self.assertEqual(call["env"]["TF_INPUT"], "0")
            self.assertTrue(set(call["argv"]).isdisjoint({"apply", "import", "destroy"}))
        env = calls[1]["env"]
        for name, value in {
            "project_id": PROJECT, "location": "europe", "key_ring": "play-signing", "key": "upload",
            "state_bucket": BUCKET, "state_bucket_location": "EU", "github_repository": REPOSITORY,
            "github_repository_id": REPOSITORY_ID, "pool_id": "play-signing", "provider_id": "github-actions",
            "check_pool_id": "github-check", "check_provider_id": "github-actions",
            "organization_domain": "example.com",
            "alert_email": ALERT_EMAIL, "reviewer_token_creators": TOKEN_CREATORS,
        }.items():
            self.assertEqual(env[f"TF_VAR_{name}"], value)
        self.assertTrue(summary.startswith("## Google Cloud setup of the Play upload signing: passed"))
        self.assertNotIn("::error", out)

    def test_exit_2_lists_the_changes_and_never_leaks_the_diff(self):
        listing = plan_json(
            ("google_kms_key_ring.ring", ["no-op"]),
            ("data.google_project.this", ["read"]),
            ("google_project_iam_audit_config.kms", ["update"]),
            ("google_iam_workload_identity_pool.signing", ["delete", "create"]),
            outputs={"key": {"actions": ["update"]}, "state_bucket": {"actions": ["no-op"]}},
        )
        os.environ.update(
            STUB_PLAN_EXIT="2", STUB_SHOW_STDOUT=listing,
            STUB_PLAN_STDOUT=f"~ exempted_members = [ {PERSON!r} ]\n", STUB_PLAN_STDERR=f"warning: {PERSON}\n",
        )
        self.addCleanup(lambda: [os.environ.pop(k, None) for k in ("STUB_PLAN_EXIT", "STUB_SHOW_STDOUT", "STUB_PLAN_STDOUT", "STUB_PLAN_STDERR")])
        code, out, err, summary = self.run_main()
        self.assertEqual(code, 1)
        self.assertEqual([c["argv"][0] for c in self.tofu_calls()], ["init", "plan", "show"])
        self.assertIn("-json", self.tofu_calls()[2]["argv"])
        self.assertIn("3 changes pending: run tofu plan with the configuration to see them, and apply from the change's branch", summary)
        self.assertIn("- google_project_iam_audit_config.kms: update", summary)
        self.assertIn("- google_iam_workload_identity_pool.signing: delete,create", summary)
        self.assertIn("- output key: update", summary)
        self.assertNotIn("google_kms_key_ring.ring", summary)
        self.assertNotIn("data.google_project.this", summary)
        for text in (out, err, summary):
            self.assertNotIn("owner@example.com", text)
        plan_file = Path(os.environ["RUNNER_TEMP"]) / "check-play-signing.plan.txt"
        self.assertIn("owner@example.com", plan_file.read_text())
        self.assert_only_row_fails(summary, check.ROWS[1])
        self.assertEqual(out.count("::error::"), 1)

    def test_changes_are_cut_after_30(self):
        listing = plan_json(*[(f"google_thing.n{i}", ["update"]) for i in range(35)])
        os.environ.update(STUB_PLAN_EXIT="2", STUB_SHOW_STDOUT=listing)
        self.addCleanup(lambda: [os.environ.pop(k, None) for k in ("STUB_PLAN_EXIT", "STUB_SHOW_STDOUT")])
        _, _, _, summary = self.run_main()
        self.assertIn("35 changes pending", summary)
        self.assertIn("- google_thing.n29: update", summary)
        self.assertNotIn("google_thing.n30", summary)
        self.assertIn("- and 5 more", summary)

    def test_other_exit_codes_fail_with_the_last_lines(self):
        for variables, reason in (
            ({"STUB_PLAN_EXIT": "1", "STUB_PLAN_STDERR": "Error: boom\n"}, "tofu plan failed (exit 1): Error: boom"),
            ({"STUB_INIT_EXIT": "1"}, "tofu init failed (exit 1)"),
        ):
            with unittest.mock.patch.dict(os.environ, variables):
                _, _, _, summary = self.run_main()
            self.assert_only_row_fails(summary, check.ROWS[1], reason)
            self.log.unlink(missing_ok=True)

    def test_timeout_fails(self):
        real = subprocess.run

        def slow(arguments, **kwargs):
            if arguments[1] == "plan":
                raise subprocess.TimeoutExpired(arguments, 600)
            return real(arguments, **kwargs)

        with unittest.mock.patch.object(check.subprocess, "run", slow):
            _, _, _, summary = self.run_main()
        self.assert_only_row_fails(summary, check.ROWS[1], "tofu plan timed out after 600 s")

    def test_show_fails_or_does_not_parse(self):
        for variables, reason in (
            ({"STUB_SHOW_EXIT": "1"}, "changes are pending, but tofu show failed (exit 1)"),
            ({"STUB_SHOW_STDOUT": f"not json {PERSON}"}, "changes are pending, but tofu show failed (exit 0)"),
        ):
            with unittest.mock.patch.dict(os.environ, {"STUB_PLAN_EXIT": "2", **variables}):
                code, out, err, summary = self.run_main()
            self.assert_only_row_fails(summary, check.ROWS[1], reason)
            for text in (out, err, summary):
                self.assertNotIn("owner@example.com", text)

    def test_without_tofu_the_plan_fails_and_the_assertions_run(self):
        with unittest.mock.patch.object(check.shutil, "which", return_value=None):
            code, _, _, summary = self.run_main()
        self.assertEqual(code, 1)
        self.assert_only_row_fails(summary, check.ROWS[1], "tofu was not found: the step Set up OpenTofu failed")
        self.assertIn(("POST", f"{CRM}{PROJECT}:testIamPermissions"), [(c[0], c[1]) for c in self.calls])

    def test_unreadable_bucket_skips_the_plan(self):
        del self.answers[("GET", f"https://storage.googleapis.com/storage/v1/b/{BUCKET}")]
        _, _, _, summary = self.run_main()
        self.assert_only_row_fails(summary, check.ROWS[1], "the state bucket's location could not be read, so the plan did not run")
        self.assertEqual(self.tofu_calls(), [])


class AssertionTest(Case):
    def fails(self, row, *texts):
        code, out, err, summary = self.run_main()
        self.assertEqual(code, 1, summary)
        self.assert_only_row_fails(summary, row, *texts)
        self.assertEqual(out.count("::error::"), 1)
        self.assertIn("1 checks failed", out)
        self.assertNotIn(TOKEN, out + err + summary)
        return summary

    def passes(self):
        code, out, err, summary = self.run_main()
        self.assertEqual(code, 0, summary + out + err)
        self.assertEqual(summary.count("✅"), len(check.ROWS))
        self.assertEqual(out.count("::error::"), 0)
        self.assertNotIn("owner@example.com", out + err + summary)

    def versions(self, *extra):
        return self.body("GET", f"{KMS}{KEY}/cryptoKeyVersions?view=FULL")["cryptoKeyVersions"] + list(extra)

    def set_versions(self, versions):
        self.put("GET", f"{KMS}{KEY}/cryptoKeyVersions?view=FULL", {"cryptoKeyVersions": versions})

    def test_healthy_project_passes(self):
        self.passes()

    def test_the_key(self):
        key = self.body("GET", KMS + KEY)
        imported = copy.deepcopy(key)
        imported["importOnly"] = True
        self.put("GET", KMS + KEY, imported)
        self.fails("The HSM key", "import-only")
        software = copy.deepcopy(key)
        software["versionTemplate"]["protectionLevel"] = "SOFTWARE"
        self.put("GET", KMS + KEY, software)
        self.fails("The HSM key", "SOFTWARE, not HSM")
        self.put("GET", KMS + KEY, key)
        first = self.versions()[0]
        self.set_versions([first, {**first, "name": f"{KEY}/cryptoKeyVersions/2"}])
        self.fails("The HSM key", "2 enabled versions, not one")
        self.set_versions([])
        self.fails("The HSM key", "0 enabled versions, not one")
        self.set_versions([{**first, "attestation": None}])
        self.fails("The HSM key", "has no HSM attestation")
        self.set_versions([{**first, "importJob": "x"}])
        self.fails("The HSM key", "was imported")

    def test_other_versions(self):
        first = self.versions()[0]
        for state in ("DISABLED", "DESTROY_SCHEDULED", "DESTROYED"):
            self.set_versions([first, {"name": f"{KEY}/cryptoKeyVersions/2", "state": state, "protectionLevel": "HSM"}])
            self.passes()
        for state in ("PENDING_IMPORT", "IMPORT_FAILED"):
            self.set_versions([first, {"name": f"{KEY}/cryptoKeyVersions/2", "state": state, "protectionLevel": "HSM"}])
            self.fails("The HSM key", f"in state {state}")
        self.set_versions([first, {"name": f"{KEY}/cryptoKeyVersions/2", "state": "DISABLED", "protectionLevel": "HSM", "importJob": "j"}])
        self.fails("The HSM key", "was imported")
        self.set_versions([first, {"name": f"{KEY}/cryptoKeyVersions/2", "state": "DISABLED", "protectionLevel": "SOFTWARE"}])
        self.fails("The HSM key", "not HSM")

    def test_the_key_ring_policy(self):
        url = f"{KMS}{KEY_RING}:getIamPolicy?options.requestedPolicyVersion=3"
        role = f"projects/{PROJECT}/roles/playUploadSigner"
        for bindings, text in (
            ([{"role": role, "members": [SIGNING_PRINCIPAL, "group:team@example.com"]}], "does not hold only the signing pool's principal set; other members: group"),
            ([{"role": role, "members": [SIGNING_PRINCIPAL]}, {"role": "roles/viewer", "members": [PERSON]}], "2 bindings, not one"),
            ([{"role": role, "members": [SIGNING_PRINCIPAL], "condition": {"title": "t"}}], "is conditional"),
            ([{"role": "roles/cloudkms.signerVerifier", "members": [SIGNING_PRINCIPAL]}], "not projects/"),
            ([{"role": role, "members": [CHECK_PRINCIPAL]}], "other members:"),
            ([], "0 bindings, not one"),
        ):
            self.put("GET", url, {"bindings": bindings})
            summary = self.fails("The key ring's policy", text)
            self.assertNotIn("owner@example.com", summary)
            self.assertNotIn("team@example.com", summary)

    def test_the_key_policy(self):
        url = f"{KMS}{KEY}:getIamPolicy?options.requestedPolicyVersion=3"
        self.put("GET", url, {"bindings": [{"role": "roles/cloudkms.admin", "members": [PERSON]}]})
        summary = self.fails("The key's policy", "binding for roles/cloudkms.admin (user)")
        self.assertNotIn("owner@example.com", summary)
        self.put("GET", url, {}, status=404)
        self.fails("The key's policy", "failed with HTTP 404")

    def test_the_project_policy(self):
        url = f"{CRM}{PROJECT}:getIamPolicy"
        base = self.body("POST", url)

        def changed(edit):
            policy = copy.deepcopy(base)
            edit(policy)
            self.put("POST", url, policy)

        agents = {
            "kms": f"serviceAccount:service-{NUMBER}@gcp-sa-cloudkms.iam.gserviceaccount.com",
            "services": f"serviceAccount:{NUMBER}@cloudservices.gserviceaccount.com",
        }
        changed(lambda p: p["bindings"][0]["members"].append("user:second@example.com"))
        self.fails("The project's policy", "2 owners")
        changed(lambda p: p["bindings"].append({"role": "roles/viewer", "members": ["group:g@example.com"]}))
        summary = self.fails("The project's policy", "granted to a member of type group")
        self.assertNotIn("g@example.com", summary)
        changed(lambda p: p["bindings"].append({"role": "roles/viewer", "members": ["deleted:user:x@example.com?uid=1"]}))
        summary = self.fails("The project's policy", "type deleted:user")
        self.assertNotIn("x@example.com", summary)
        changed(lambda p: p["bindings"].append({"role": "roles/viewer", "members": ["principal://iam.googleapis.com/locations/global/workforcePools/p/subject/x@example.com"]}))
        summary = self.fails("The project's policy", "type principal")
        self.assertNotIn("x@example.com", summary)
        changed(lambda p: p["bindings"].append({"role": "roles/viewer", "members": ["allUsers"]}))
        self.fails("The project's policy", "type allUsers")
        changed(lambda p: p["bindings"][0].update(condition={"title": "t"}))
        self.fails("The project's policy", "is conditional")
        changed(lambda p: p["bindings"].append({"role": "roles/editor", "members": ["serviceAccount:me@keltkey-play-signing.iam.gserviceaccount.com"]}))
        self.fails("The project's policy", "service account serviceAccount:me@keltkey-play-signing.iam.gserviceaccount.com")
        changed(lambda p: p["bindings"].append({"role": "roles/cloudkms.signerVerifier", "members": ["serviceAccount:service-1@other-project.iam.gserviceaccount.com"]}))
        self.fails("The project's policy", "roles/cloudkms.signerVerifier is granted to the service account")
        changed(lambda p: p["bindings"].append({"role": "roles/editor", "members": [agents["kms"]]}))
        self.fails("The project's policy", "roles/editor is granted to the service account")
        changed(lambda p: p["bindings"].append({"role": "roles/owner", "members": [agents["services"]]}))
        self.fails("The project's policy", "roles/owner is granted")
        changed(lambda p: p["bindings"].append({"role": "roles/viewer", "members": [CHECK_PRINCIPAL]}))
        self.fails("The project's policy", "roles/viewer is granted")
        changed(lambda p: p["bindings"].__delitem__(3))
        self.fails("The project's policy", "does not hold playSigningChecker")
        changed(lambda p: p["bindings"].__delitem__(slice(1, 3)))
        self.passes()
        changed(lambda p: p["bindings"].__delitem__(slice(1, 2)))
        self.passes()
        changed(lambda p: p.pop("auditConfigs"))
        self.fails("The project's policy", "0 audit configurations")
        changed(lambda p: p["auditConfigs"][0]["auditLogConfigs"].pop())
        self.fails("The project's policy", "DATA_READ, not DATA_READ and DATA_WRITE")
        changed(lambda p: p["auditConfigs"][0]["auditLogConfigs"].append({"logType": "ADMIN_READ"}))
        self.fails("The project's policy", "ADMIN_READ")
        changed(lambda p: p["auditConfigs"][0]["auditLogConfigs"][0].update(exemptedMembers=[PERSON]))
        summary = self.fails("The project's policy", "exempts members")
        self.assertNotIn("owner@example.com", summary)

    def test_pools_and_providers(self):
        for pool, row in (("play-signing", check.ROWS[11]), ("github-check", check.ROWS[12])):
            pool_url = f"{IAM}{POOLS}/{pool}"
            providers_url = pool_url + "/providers"
            pool_body = self.body("GET", pool_url)
            first = self.body("GET", providers_url)["workloadIdentityPoolProviders"][0]

            def with_provider(edit, extra=None):
                changed = copy.deepcopy(first)
                edit(changed)
                self.put("GET", providers_url, {"workloadIdentityPoolProviders": [changed] + (extra or [])})

            self.put("GET", pool_url, {"state": "DELETED"})
            self.fails(row, "DELETED, not ACTIVE")
            self.put("GET", pool_url, {"state": "ACTIVE", "disabled": True})
            self.fails(row, "pool is disabled")
            self.put("GET", pool_url, pool_body)
            with_provider(lambda p: None, [{**first, "name": f"{POOLS}/{pool}/providers/by-hand"}])
            self.fails(row, "2 providers, not one")
            with_provider(lambda p: p.update(disabled=True))
            self.fails(row, "is disabled")
            with_provider(lambda p: p.update(state="DELETED"))
            self.fails(row, "DELETED, not ACTIVE")
            with_provider(lambda p: p.update(attributeCondition="assertion.repository_id == 'x'"))
            self.fails(row, "a different attribute condition")
            with_provider(lambda p: p["attributeMapping"].update({"attribute.x": "assertion.x"}))
            self.fails(row, "a different attribute mapping")
            with_provider(lambda p: p["oidc"].update(jwksJson="{}"))
            self.fails(row, "has jwksJson")
            with_provider(lambda p: p["oidc"].update(allowedAudiences=["x"]))
            self.fails(row, "has allowedAudiences")
            with_provider(lambda p: p["oidc"].update(allowedAudiences=[]))
            self.passes()
            with_provider(lambda p: p["oidc"].update(other="x"))
            self.fails(row, "extra keys other")
            with_provider(lambda p: p["oidc"].update(issuerUri="https://evil.example"))
            self.fails(row, "issuer https://evil.example")
            self.put("GET", providers_url, {"workloadIdentityPoolProviders": [first]})

    def test_signing_condition_names_play_signing(self):
        url = f"{IAM}{POOLS}/play-signing/providers"
        providers = self.body("GET", url)
        providers["workloadIdentityPoolProviders"][0]["attributeCondition"] = providers["workloadIdentityPoolProviders"][0]["attributeCondition"].replace("play-signing", OLD_ENVIRONMENT)
        self.put("GET", url, providers)
        self.fails("The signing pool `play-signing`", "a different attribute condition")

    def test_keys_of_the_key_ring(self):
        self.put("GET", f"{KMS}{KEY_RING}/cryptoKeys", {"cryptoKeys": [{"name": KEY}, {"name": f"{KEY_RING}/cryptoKeys/other"}]})
        self.fails("The keys of the key ring", "2 keys, not only upload: other, upload")

    def test_own_rights(self):
        self.put("POST", f"{KMS}{KEY}:testIamPermissions", {"permissions": ["cloudkms.cryptoKeyVersions.useToSign"]})
        self.fails("The check's own rights", "holds cloudkms.cryptoKeyVersions.useToSign")
        sent = [c for c in self.calls if c[0] == "POST" and c[1].endswith(":testIamPermissions")]
        self.assertEqual(len(sent), 5)
        self.assertIn("cloudkms.cryptoKeyVersions.useToSign", sent[0][3]["permissions"])
        self.assertEqual([c for c in self.calls if "organizations/" in c[1] and c[1].endswith(":testIamPermissions")], [])

    def test_http_404_on_the_key_and_on_test_iam_permissions(self):
        self.put("POST", f"{KMS}{KEY}:testIamPermissions", {"error": {"message": "gone"}}, status=404)
        self.fails("The check's own rights", f"POST {KMS}{KEY}:testIamPermissions failed with HTTP 404: gone")
        self.put("POST", f"{KMS}{KEY}:testIamPermissions", {})
        del self.answers[("GET", KMS + KEY)]
        code, _, _, summary = self.run_main()
        self.assertEqual(code, 1)
        self.assertIn("failed with HTTP 404", self.row(summary, "The HSM key"))

    def test_a_21st_page_fails_its_row(self):
        first = self.body("GET", f"{KMS}{KEY_RING}/cryptoKeys")
        url = f"{KMS}{KEY_RING}/cryptoKeys"
        self.put("GET", url, {**first, "nextPageToken": "t0"})
        for i in range(20):
            self.put("GET", f"{url}?pageToken=t{i}", {**first, "nextPageToken": f"t{i + 1}"})
        self.fails("The keys of the key ring", "more than 20 pages")

    def test_pages_are_followed(self):
        first = self.versions()[0]
        url = f"{KMS}{KEY}/cryptoKeyVersions?view=FULL"
        self.put("GET", url, {"cryptoKeyVersions": [first], "nextPageToken": "n"})
        self.put("GET", url + "&pageToken=n", {"cryptoKeyVersions": [{"name": "x/2", "state": "DESTROYED", "protectionLevel": "HSM"}]})
        self.passes()

    def test_a_403_and_a_network_error_do_not_stop_the_others(self):
        self.put("POST", f"{CRM}{PROJECT}:getIamPolicy", {"error": {"message": "denied"}}, status=403)
        self.answers[("GET", f"{IAM}projects/{PROJECT}/serviceAccounts")] = (200, OSError("timed out"))
        code, out, _, summary = self.run_main()
        self.assertEqual(code, 1)
        self.assertEqual(summary.count("❌"), 2)
        self.assertIn("failed with HTTP 403: denied", self.row(summary, "The project's policy"))
        self.assertIn("timed out", self.row(summary, "The project's service accounts"))
        self.assertIn("2 checks failed", out)
        self.assertEqual(len([c for c in self.calls if c[0] == "POST" and c[1].endswith(":testIamPermissions")]), 5)

    def test_project_number_mismatch(self):
        self.put("GET", CRM + PROJECT, {"projectNumber": "999", "parent": {"type": "organization", "id": "123456789"}})
        self.fails("The settings", "has 999")

    def test_all_calls_are_reads_with_the_token_in_the_header_only(self):
        self.passes()
        for method, url, token, body in self.calls:
            self.assertEqual(token, TOKEN)
            self.assertTrue(method == "GET" or url.endswith((":getIamPolicy", ":getIamPolicy?options.requestedPolicyVersion=3", ":testIamPermissions")), url)
            self.assertNotIn(TOKEN, url)


class OrganisationTest(Case):
    """The settings, plan inputs, rows and summary that play-signing-organisation adds (design §10.1)."""

    def test_settings(self):
        for value, ok in (("", True), ("123", True), ("org-1", False)):
            _, problems = check.read_settings({**ENV, "ORGANIZATION": value})
            self.assertEqual(problems == [], ok, value)
        _, problems = check.read_settings({**ENV, "ORGANIZATION": "org-1"})
        self.assertEqual(
            problems,
            ["The repository variable PLAY_SIGNING_ORGANIZATION is not an organisation id: org-1. Set it to the organisation's number, as gcloud organizations list shows it, or delete it for a project without an organisation."],
        )
        _, problems = check.read_settings({**ENV, "ORGANIZATION_DOMAIN": ""})
        self.assertEqual(len(problems), 1)
        self.assertIn("The repository variable PLAY_SIGNING_ORGANIZATION_DOMAIN is not set.", problems[0])
        _, problems = check.read_settings({**ENV, "ORGANIZATION_DOMAIN": "Example.com"})
        self.assertEqual(
            problems,
            ["The repository variable PLAY_SIGNING_ORGANIZATION_DOMAIN is not a domain in lower case: Example.com. Set it to the output organization_domain of the configuration."],
        )

    def test_plan_inputs(self):
        code, out, err, summary = self.run_main()
        self.assertEqual(code, 0, out + err)
        env = self.tofu_calls()[1]["env"]
        self.assertEqual(env["TF_VAR_organization_domain"], "example.com")
        self.assertEqual(env["TF_VAR_alert_email"], ALERT_EMAIL)
        self.assertEqual(env["TF_VAR_reviewer_token_creators"], TOKEN_CREATORS)
        self.log.unlink()
        code, out, err, _ = self.run_main(ORG_LOG_SINK_WRITER="serviceAccount:service-org-1@gcp-sa-logging.iam.gserviceaccount.com")
        self.assertEqual(code, 0, out + err)
        self.assertNotIn("TF_VAR_org_log_sink_writer", self.tofu_calls()[1]["env"])
        values, problems = check.read_settings({**ENV, "ORG_LOG_SINK_WRITER": "user:owner@example.com"})
        self.assertEqual(problems, [])
        self.assertNotIn("org_log_sink_writer", values)
        self.log.unlink()
        alert = "the repository secret PLAY_SIGNING_ALERT_EMAIL is not set, so the plan did not run: set it as TECHNICAL.md, Checking the Google Cloud setup, says"
        creators = "the repository secret PLAY_SIGNING_REVIEWER_TOKEN_CREATORS is not set, so the plan did not run: set it as TECHNICAL.md, Checking the Google Cloud setup, says"
        for variables, reason in (
            ({"TF_VAR_alert_email": ""}, alert),
            ({"TF_VAR_reviewer_token_creators": ""}, creators),
            ({"TF_VAR_alert_email": "", "TF_VAR_reviewer_token_creators": ""}, alert),
        ):
            with unittest.mock.patch.dict(os.environ, variables):
                _, _, _, summary = self.run_main()
            self.assert_only_row_fails(summary, check.ROWS[1], reason)
            self.assertEqual(self.tofu_calls(), [])

    def test_no_echo(self):
        listing = plan_json(
            ("google_monitoring_notification_channel.email", ["update"]),
            ("google_service_account_iam_policy.reviewer", ["update"]),
        )
        secrets = ("alerts@example.com", "owner@example.com", "other@example.com")
        project = f"{CRM}{PROJECT}:getIamPolicy"
        policy = self.body("POST", project)
        policy["bindings"][0]["members"].append("user:other@example.com")
        self.put("POST", project, policy)
        account = f"{IAM}projects/{PROJECT}/serviceAccounts/{REVIEWER}:getIamPolicy"
        self.put("POST", account, {"bindings": [{"role": check.TOKEN_CREATOR, "members": [PERSON, "user:other@example.com"]}]})
        runs = [{"STUB_PLAN_EXIT": "2", "STUB_SHOW_STDOUT": listing, "STUB_PLAN_STDOUT": f"~ {ALERT_EMAIL} {TOKEN_CREATORS}\n"}]
        runs += [{"TF_VAR_alert_email": ""}, {"TF_VAR_reviewer_token_creators": ""}]
        for variables in runs:
            with unittest.mock.patch.dict(os.environ, variables):
                code, out, err, summary = self.run_main()
            self.assertEqual(code, 1)
            for text in (out, err, summary):
                for secret in secrets:
                    self.assertNotIn(secret, text)
                self.assertFalse(any(line.startswith("::add-mask::") for line in text.splitlines()))

    def test_organisation(self):
        url = CRM + PROJECT
        base = {"projectNumber": NUMBER}
        row = check.ROWS[2]
        cases = (
            ("123456789", {"type": "organization", "id": "123456789"}, None, "in the organisation `123456789`"),
            ("123456789", {"type": "organization", "id": "42"}, "the project lies in the organisation 42, not in 123456789", None),
            ("123456789", {"type": "folder", "id": "7"}, "the project lies in the folder 7, not directly in the organisation 123456789", None),
            ("123456789", None, "the project lies in no organisation, not in 123456789", None),
            ("", None, None, "in no organisation"),
            ("", {"type": "folder", "id": "7"}, "the project lies in the folder 7, but PLAY_SIGNING_ORGANIZATION is not set: set it to the organisation's id", None),
            ("", {"type": "organization", "id": "42"}, "the project lies in the organization 42, but PLAY_SIGNING_ORGANIZATION is not set: set it to the organisation's id", None),
        )
        for organization, parent, reason, detail in cases:
            self.put("GET", url, {**base, **({"parent": parent} if parent else {})})
            code, _, _, summary = self.run_main(ORGANIZATION=organization)
            if reason:
                self.assertEqual(code, 1)
                self.assert_only_row_fails(summary, row, reason)
            else:
                self.assertEqual(code, 0, summary)
                self.assertIn(detail, self.row(summary, row))
        self.put("GET", url, {}, status=403)
        _, _, _, summary = self.run_main()
        self.assertIn("failed with HTTP 403", self.row(summary, row))
        self.assertIn("failed with HTTP 403", self.row(summary, check.ROWS[0]))

    def policy_fails(self, edit, *texts):
        url = f"{CRM}{PROJECT}:getIamPolicy"
        base = self.body("POST", url)
        policy = copy.deepcopy(base)
        edit(policy)
        self.put("POST", url, policy)
        code, out, _, summary = self.run_main()
        self.assertEqual(code, 1, summary)
        self.assert_only_row_fails(summary, check.ROWS[9], *texts)
        for address in ("owner@example.com", "second@example.com", "Owner@Example.com"):
            self.assertNotIn(address, summary + out)
        self.put("POST", url, base)

    def test_project_policy(self):
        code, _, _, summary = self.run_main()
        self.assertEqual(code, 0, summary)
        self.assertIn("4 service agents", self.row(summary, check.ROWS[9]))
        self.assertIn("`playSigningChecker` for the check's service account", self.row(summary, check.ROWS[9]))
        self.assertNotIn("log sink writer", self.row(summary, check.ROWS[9]))
        self.policy_fails(
            lambda p: p["bindings"].append({"role": CHECKER_ROLE, "members": [CHECK_PRINCIPAL]}),
            f"the role {CHECKER_ROLE} is granted to a member of type principalSet",
        )
        self.policy_fails(
            lambda p: p["bindings"].append({"role": "roles/viewer", "members": [CHECK_PRINCIPAL]}),
            "the role roles/viewer is granted to a member of type principalSet",
        )
        self.policy_fails(
            lambda p: p["bindings"].__delitem__(3), "the check's service account does not hold playSigningChecker"
        )
        self.policy_fails(lambda p: p["bindings"].pop(4), f"the reviewer's service account lacks the role {check.REVIEWER_ROLES[0]}")
        self.policy_fails(
            lambda p: p["bindings"].append({"role": "roles/viewer", "members": [f"serviceAccount:{REVIEWER}"]}),
            "the reviewer's service account holds the role roles/viewer, which is not one of its four roles",
        )
        self.policy_fails(
            lambda p: p["bindings"].append({"role": "roles/logging.logWriter", "members": ["serviceAccount:service-org-1@gcp-sa-logging.iam.gserviceaccount.com"]}),
            "the role roles/logging.logWriter is granted to the service account serviceAccount:service-org-1@gcp-sa-logging.iam.gserviceaccount.com",
        )
        self.policy_fails(lambda p: p["bindings"][0]["members"].append("user:second@example.com"), "2 owners")
        self.policy_fails(lambda p: p["bindings"][0].update(members=["user:owner@elsewhere.example"]), "the project's owner is not an account of the organisation's domain")
        url = f"{CRM}{PROJECT}:getIamPolicy"
        policy = self.body("POST", url)
        policy["bindings"][0]["members"] = ["user:Owner@Example.com"]
        policy["bindings"] = [b for b in policy["bindings"] if b["role"] not in ("roles/monitoring.notificationServiceAgent", "roles/logging.serviceAgent")]
        self.put("POST", url, policy)
        code, _, _, summary = self.run_main()
        self.assertEqual(code, 0, summary)

    def test_service_accounts(self):
        row = check.ROWS[10]
        accounts_url = f"{IAM}projects/{PROJECT}/serviceAccounts"
        creator = {"role": check.TOKEN_CREATOR, "members": [PERSON]}
        other = {"email": f"other@{PROJECT}.iam.gserviceaccount.com"}
        both = [{"email": REVIEWER}, {"email": CHECKER}]

        def fails(*texts):
            code, _, _, summary = self.run_main()
            self.assertEqual(code, 1, summary)
            self.assert_only_row_fails(summary, row, *texts)
            for address in ("owner@example.com", "stranger@example.net", "Owner@Example.com"):
                self.assertNotIn(address, summary)

        def account_calls(email):
            return [c for c in self.calls if f"/{email}/keys" in c[1] or c[1].endswith(f"/{email}:getIamPolicy")]

        code, _, _, summary = self.run_main()
        self.assertEqual(code, 0, summary)
        self.assertIn("the reviewer's and the check's: enabled, no key", self.row(summary, row))
        self.put("GET", accounts_url, {"accounts": [*both, other]})
        fails(f"the project has 3 service accounts, not only {REVIEWER} and {CHECKER}: {REVIEWER}, {CHECKER}, {other['email']}")
        self.put("GET", accounts_url, {"accounts": [other]})
        fails(
            f"the project has no service account {REVIEWER}",
            f"the project has no service account {CHECKER}",
            f"the project has 1 service accounts, not only {REVIEWER} and {CHECKER}",
        )
        self.assertEqual(account_calls(REVIEWER) + account_calls(CHECKER), [])
        self.put("GET", accounts_url, {"accounts": [{"email": REVIEWER}]})
        fails(f"the project has no service account {CHECKER}")
        self.assertEqual(account_calls(CHECKER), [])
        self.assertNotEqual(account_calls(REVIEWER), [])
        self.put("GET", accounts_url, {"accounts": [{"email": CHECKER}]})
        fails(f"the project has no service account {REVIEWER}")
        self.assertEqual(account_calls(REVIEWER), [])
        self.put("GET", accounts_url, {})
        fails(f"the project has no service account {REVIEWER}", f"the project has no service account {CHECKER}")
        for email in (REVIEWER, CHECKER):
            self.put("GET", accounts_url, {"accounts": [{**a, **({"disabled": True} if a["email"] == email else {})} for a in both]})
            fails(f"the service account {email} is disabled")
            self.put("GET", accounts_url, {"accounts": both})
            keys_url = f"{accounts_url}/{email}/keys?keyTypes=USER_MANAGED"
            self.put("GET", keys_url, {"keys": [{"name": "k"}]})
            fails(f"the service account {email} has 1 user-managed keys")
            self.put("GET", keys_url, {})
        policy_url = f"{accounts_url}/{REVIEWER}:getIamPolicy"
        for bindings, text in (
            ([creator, {"role": "roles/viewer", "members": [PERSON]}], f"has a binding for the role roles/viewer, not only {check.TOKEN_CREATOR}"),
            ([{**creator, "condition": {"title": "t"}}], f"a binding on the service account {REVIEWER} is conditional"),
            ([], f"the service account {REVIEWER} has no token creator"),
            ([{"role": check.TOKEN_CREATOR, "members": ["serviceAccount:x@p.iam.gserviceaccount.com"]}], f"a token creator of {REVIEWER} is a member of type serviceAccount, not a user"),
            ([{"role": check.TOKEN_CREATOR, "members": ["group:g@example.com"]}], f"a token creator of {REVIEWER} is a member of type group, not a user"),
            ([{"role": check.TOKEN_CREATOR, "members": ["user:stranger@example.net"]}], f"a token creator of {REVIEWER} is not an account of the organisation's domain"),
        ):
            self.put("POST", policy_url, {"bindings": bindings})
            fails(text)
        for members in (["user:Owner@Example.com"], [PERSON, "user:second@example.com"]):
            self.put("POST", policy_url, {"bindings": [{"role": check.TOKEN_CREATOR, "members": members}]})
            code, _, _, summary = self.run_main()
            self.assertEqual(code, 0, summary)

    def test_the_checkers_policy(self):
        row = check.ROWS[10]
        policy_url = f"{IAM}projects/{PROJECT}/serviceAccounts/{CHECKER}:getIamPolicy"
        user = check.WORKLOAD_IDENTITY_USER
        for bindings, text in (
            ([{"role": user, "members": [CHECK_PRINCIPAL]}, {"role": "roles/iam.serviceAccountTokenCreator", "members": [CHECK_PRINCIPAL]}],
             f"has a binding for the role roles/iam.serviceAccountTokenCreator, not only {user}"),
            ([{"role": user, "members": [CHECK_PRINCIPAL], "condition": {"title": "t"}}], f"a binding on the service account {CHECKER} is conditional"),
            ([{"role": user, "members": [CHECK_PRINCIPAL, SIGNING_PRINCIPAL]}], f"a member of type principalSet may impersonate {CHECKER}, not only the check pool's principal set"),
            ([{"role": user, "members": [CHECK_PRINCIPAL, PERSON]}], f"a member of type user may impersonate {CHECKER}"),
            ([{"role": user, "members": [SIGNING_PRINCIPAL]}], "a member of type principalSet may impersonate"),
            ([], f"nothing allows the check pool's principal set to impersonate {CHECKER}"),
        ):
            self.put("POST", policy_url, {"bindings": bindings})
            code, out, _, summary = self.run_main()
            self.assertEqual(code, 1, summary)
            self.assert_only_row_fails(summary, row, text)
            self.assertNotIn("owner@example.com", summary + out)

    def test_own_rights_on_the_service_accounts(self):
        for email in (REVIEWER, CHECKER):
            url = f"{IAM}projects/-/serviceAccounts/{email}:testIamPermissions"
            self.put("POST", url, {"permissions": ["iam.serviceAccounts.getAccessToken"]})
            code, _, _, summary = self.run_main()
            self.assertEqual(code, 1)
            self.assert_only_row_fails(summary, check.ROWS[13], "the check's identity holds iam.serviceAccounts.getAccessToken")
            sent = [c for c in self.calls if c[1].endswith(f"{email}:testIamPermissions")]
            self.assertEqual(sent[0][3]["permissions"], check.SERVICE_ACCOUNT_FORBIDDEN)
            self.put("POST", url, {})

    def test_own_rights_on_the_organisation_role(self):
        row = check.ROWS[13]
        wanted = list(check.ORGANIZATION_CHECKER_PERMISSIONS)
        code, _, _, summary = self.run_main()
        self.assertEqual(code, 0, summary)
        self.assertIn("no right to sign or change", self.row(summary, row))
        self.assertNotIn("skipped", self.row(summary, row))
        for role, text in (
            ({"includedPermissions": wanted + ["cloudkms.cryptoKeyVersions.useToSign"]}, "holds cloudkms.cryptoKeyVersions.useToSign, which is not one of its three"),
            ({"includedPermissions": wanted[:2]}, f"lacks {wanted[2]}"),
            ({"includedPermissions": wanted, "deleted": True}, "playSigningOrganizationChecker is deleted"),
        ):
            self.put(*ORG_ROLE_GET, role)
            code, _, _, summary = self.run_main()
            self.assertEqual(code, 1, summary)
            self.assert_only_row_fails(summary, row, text)
            self.assertEqual([c for c in self.calls if c[1].endswith(f"organizations/{ORG}:testIamPermissions")], [])
            self.assertEqual([c[0] for c in self.calls if c[1] == ORG_ROLE_GET[1]], ["GET"])

    def organisation_fails(self, row, edit, *texts):
        base = self.body(*ORG_IAM)
        policy = copy.deepcopy(base)
        edit(policy)
        self.put(*ORG_IAM, policy)
        code, out, _, summary = self.run_main()
        self.assertEqual(code, 1, summary)
        self.assert_only_row_fails(summary, row, *texts)
        for address in ("owner@example.com", "second@example.com", "Owner@Example.com", "stranger@example.net", "x@example.com"):
            self.assertNotIn(address, summary + out)
        self.put(*ORG_IAM, base)

    def test_the_organisations_policy(self):
        row = check.ROWS[3]
        code, _, _, summary = self.run_main()
        self.assertEqual(code, 0, summary)
        self.assertIn("the super admin (a user account of the organisation's domain), the reviewer's two roles", self.row(summary, row))
        sent = [c for c in self.calls if c[1] == ORG_IAM[1]]
        self.assertEqual(sent[0][0], "POST")
        self.assertEqual(sent[0][3], {"options": {"requestedPolicyVersion": 3}})

        def fails(edit, *texts):
            self.organisation_fails(row, edit, *texts)

        fails(lambda p: p["bindings"].append({"role": "roles/resourcemanager.projectCreator", "members": ["domain:example.com"]}),
              "the role roles/resourcemanager.projectCreator is granted to a member of type domain")
        fails(lambda p: p["bindings"].append({"role": "roles/billing.creator", "members": ["domain:example.com"]}),
              "roles/billing.creator is granted to a member of type domain")
        fails(lambda p: p["bindings"].append({"role": "roles/iam.organizationRoleAdmin", "members": [PERSON]}),
              "roles/iam.organizationRoleAdmin is granted to a member of type user")
        fails(lambda p: p["bindings"][0]["members"].append("user:second@example.com"),
              f"{check.ORGANIZATION_ADMIN} has 2 user members, not one")
        fails(lambda p: p["bindings"][0].update(members=[]), f"{check.ORGANIZATION_ADMIN} has 0 user members, not one")
        fails(lambda p: p["bindings"][0].update(members=["user:stranger@example.net"]),
              "the organisation's Organization Administrator is not an account of the organisation's domain")
        fails(lambda p: p["bindings"].pop(1), f"the reviewer's service account lacks the role {check.ORGANIZATION_REVIEWER_ROLES[0]} at the organisation")
        fails(lambda p: p["bindings"].append({"role": "roles/viewer", "members": [f"serviceAccount:{REVIEWER}"]}),
              "the reviewer's service account holds the role roles/viewer at the organisation, which is not one of its two roles")
        fails(lambda p: p["bindings"].append({"role": f"organizations/{ORG}/roles/custom", "members": [f"serviceAccount:{CHECKER}"]}),
              f"the role organizations/{ORG}/roles/custom is granted to the service account {CHECKER}")
        fails(lambda p: p["bindings"][0].update(condition={"title": "t"}), f"the binding for {check.ORGANIZATION_ADMIN} is conditional")
        fails(lambda p: p["bindings"].pop(3), "the check's service account does not hold playSigningOrganizationChecker at the organisation")
        fails(lambda p: p["bindings"][3].update(members=[CHECK_PRINCIPAL]),
              f"the role {ORG_ROLE} is granted to a member of type principalSet",
              "the check's service account does not hold playSigningOrganizationChecker")
        fails(lambda p: p["bindings"].append({"role": ORG_ROLE, "members": [PERSON]}), f"the role {ORG_ROLE} is granted to a member of type user")
        fails(lambda p: p["bindings"].append({"role": "roles/viewer", "members": ["deleted:user:x@example.com?uid=1"]}),
              "of type deleted:user")
        policy = self.body(*ORG_IAM)
        policy["bindings"][0]["members"] = ["user:Owner@Example.com"]
        self.put(*ORG_IAM, policy)
        code, _, _, summary = self.run_main()
        self.assertEqual(code, 0, summary)

    def test_the_organisation_policies(self):
        row = check.ROWS[4]
        code, _, _, summary = self.run_main()
        self.assertEqual(code, 0, summary)
        self.assertIn("`iam.disableServiceAccountKeyCreation` and `iam.disableServiceAccountKeyUpload` enforced", self.row(summary, row))
        self.assertEqual([c[1] for c in self.calls if "orgpolicy" in c[1]], ORG_POLICY_URLS)
        for constraint, url in zip(CONSTRAINTS, ORG_POLICY_URLS):
            self.assertNotIn("constraints/", url)
            for answer in (
                {"spec": {"rules": [{"enforce": False}]}},
                {"spec": {"rules": [{"enforce": True, "condition": {"expression": "true"}}]}},
                {"spec": {"rules": [{"enforce": True}, {"enforce": False}]}},
                {"spec": {"rules": [{"allowAll": True}]}},
                {"spec": {}},
                {"spec": {"rules": []}},
                {},
            ):
                self.put("GET", url, answer)
                code, _, _, summary = self.run_main()
                self.assertEqual(code, 1, answer)
                self.assert_only_row_fails(summary, row, f"{constraint} is not enforced for the project")
            self.put("GET", url, {"spec": {"rules": [{"enforce": True}]}})
            code, _, _, summary = self.run_main()
            self.assertEqual(code, 0, summary)

    def test_a_403_on_each_organisation_call_names_the_permission(self):
        cases = (
            (ORG_IAM, check.ROWS[3], "resourcemanager.organizations.getIamPolicy"),
            (("GET", ORG_POLICY_URLS[0]), check.ROWS[4], "orgpolicy.policy.get"),
            (("GET", ORG_POLICY_URLS[1]), check.ROWS[4], "orgpolicy.policy.get"),
            (ORG_ROLE_GET, check.ROWS[13], "iam.roles.get"),
        )
        for key, row, permission in cases:
            original = self.answers[key]
            self.answers[key] = (403, {"error": {"message": "denied by fixture"}})
            code, _, _, summary = self.run_main()
            self.assertEqual(code, 1, summary)
            self.assert_only_row_fails(
                summary, row, f"failed with HTTP 403: denied by fixture; the check's service account needs {permission} at the organisation",
                "TECHNICAL.md, Checking the Google Cloud setup",
            )
            self.answers[key] = (500, {"error": {"message": "broken"}})
            _, _, _, summary = self.run_main()
            self.assertIn("failed with HTTP 500: broken", self.row(summary, row))
            self.assertNotIn("needs", self.row(summary, row))
            self.answers[key] = original

    def test_no_organisation_skips_the_organisation_rows(self):
        self.put("GET", CRM + PROJECT, {"projectNumber": NUMBER})
        code, out, _, summary = self.run_main(ORGANIZATION="")
        self.assertEqual(code, 0, summary + out)
        for row in (check.ROWS[3], check.ROWS[4]):
            line = self.row(summary, row)
            self.assertIn("➖", line)
            self.assertIn("skipped, no organisation", line)
        self.assertIn("no right to sign or change; the organisation skipped, no organisation", self.row(summary, check.ROWS[13]))
        self.assertIn("passed", summary)
        self.assertEqual(summary.count("✅"), len(check.ROWS) - 2)
        self.assertEqual([c for c in self.calls if "organizations/" in c[1] or "orgpolicy" in c[1]], [])

    def test_api_error_status(self):
        self.assertIsNone(check.ApiError("x").status)
        self.put("GET", CRM + PROJECT, {"error": {"message": "m"}}, status=403)
        with self.assertRaises(check.ApiError) as raised:
            check.Api(TOKEN).get(CRM + PROJECT)
        self.assertEqual(raised.exception.status, 403)
        self.answers[("GET", CRM + PROJECT)] = (200, OSError("down"))
        with self.assertRaises(check.ApiError) as raised:
            check.Api(TOKEN).get(CRM + PROJECT)
        self.assertIsNone(raised.exception.status)

    def test_settings_writes_the_service_account_to_github_output(self):
        output = Path(self.tmp.name) / "github-output.txt"
        code, _, _, _ = self.run_main("settings", GITHUB_OUTPUT=str(output))
        self.assertEqual(code, 0)
        self.assertEqual(output.read_text(), f"service_account={CHECKER}\n")
        self.assertEqual(check.checker_email({"project_id": PROJECT}), CHECKER)
        unset = {k: v for k, v in ENV.items() if k != "GITHUB_OUTPUT"}
        with contextlib.redirect_stdout(io.StringIO()):
            self.assertEqual(check.main(["check.py", "settings"], unset), 0)
        self.assertEqual(output.read_text(), f"service_account={CHECKER}\n")
        code, _, _, _ = self.run_main("settings", GITHUB_OUTPUT=str(output), HSM_PROVIDER="")
        self.assertEqual(code, 1)
        self.assertEqual(output.read_text(), f"service_account={CHECKER}\n")

    def test_fifteen_rows(self):
        self.assertEqual(len(check.ROWS), 15)
        code, _, _, summary = self.run_main()
        self.assertEqual(code, 0)
        self.assertEqual(summary.count("✅"), 15)

    def test_signature_log(self):
        row = check.ROWS[14]
        self.assertIn("400 days, locked", self.row(self.run_main()[3], row))
        for edit, text in (
            (lambda b: b.update(retentionDays=30), "keeps entries 30 days, not 400"),
            (lambda b: b.pop("locked"), "the bucket is not locked"),
            (lambda b: b.update(lifecycleState="DELETE_REQUESTED"), "the bucket is in state DELETE_REQUESTED"),
        ):
            base = copy.deepcopy(self.body(*SIGNATURE_BUCKET))
            bucket = copy.deepcopy(base)
            edit(bucket)
            self.put(*SIGNATURE_BUCKET, bucket)
            code, _, _, summary = self.run_main()
            self.assertEqual(code, 1, summary)
            self.assert_only_row_fails(summary, row, text)
            self.put(*SIGNATURE_BUCKET, base)
        for edit, text in (
            (lambda s: s.update(destination="logging.googleapis.com/projects/x/locations/global/buckets/y"), "the sink's destination is"),
            (lambda s: s.update(filter='log_id("cloudaudit.googleapis.com/data_access")'), "the sink's filter is"),
            (lambda s: s.update(disabled=True), "the sink is disabled"),
            (lambda s: s.update(exclusions=[{"name": "e"}]), "the sink has exclusions"),
        ):
            base = copy.deepcopy(self.body(*SIGNATURE_SINK))
            sink = copy.deepcopy(base)
            edit(sink)
            self.put(*SIGNATURE_SINK, sink)
            code, _, _, summary = self.run_main()
            self.assertEqual(code, 1, summary)
            self.assert_only_row_fails(summary, row, text)
            self.put(*SIGNATURE_SINK, base)
        for url in (SIGNATURE_BUCKET, SIGNATURE_SINK):
            base = self.answers.pop(url)
            code, _, _, summary = self.run_main()
            self.assertEqual(code, 1, summary)
            self.assert_only_row_fails(summary, row, "404")
            self.answers[url] = base

    def test_the_sink_writer_needs_both_roles(self):
        self.policy_fails(lambda p: p["bindings"].pop(), f"the signature log sink's writer lacks the role {check.SINK_WRITER_ROLES[1]}")


class MethodsTest(Case):
    """Each REST call uses the HTTP method of Google's REST reference (design §6); the fake answers 404 to any other."""

    def test_every_call_has_its_documented_method(self):
        code, out, err, summary = self.run_main()
        self.assertEqual(code, 0, summary + out + err)
        sent = {(method, url): body for method, url, _token, body in self.calls}
        for resource in (KEY_RING, KEY):
            self.assertIn(("GET", f"{KMS}{resource}:getIamPolicy?options.requestedPolicyVersion=3"), sent)
            self.assertIsNone(sent[("GET", f"{KMS}{resource}:getIamPolicy?options.requestedPolicyVersion=3")])
            self.assertNotIn(("POST", f"{KMS}{resource}:getIamPolicy?options.requestedPolicyVersion=3"), sent)
        post = {url for method, url in sent if method == "POST"}
        self.assertEqual(
            post,
            {
                f"{CRM}{PROJECT}:getIamPolicy",
                f"{KMS}{KEY}:testIamPermissions",
                f"{KMS}{KEY_RING}:testIamPermissions",
                f"{CRM}{PROJECT}:testIamPermissions",
                f"{IAM}projects/{PROJECT}/serviceAccounts/{REVIEWER}:getIamPolicy",
                f"{IAM}projects/-/serviceAccounts/{REVIEWER}:testIamPermissions",
                f"{IAM}projects/{PROJECT}/serviceAccounts/{CHECKER}:getIamPolicy",
                f"{IAM}projects/-/serviceAccounts/{CHECKER}:testIamPermissions",
                ORG_IAM[1],
            },
        )
        for url in (*ORG_POLICY_URLS, ORG_ROLE_GET[1]):
            self.assertIn(("GET", url), sent)
        for method, url in sent:
            if method == "GET":
                self.assertFalse(url.endswith(("testIamPermissions",)), url)
                self.assertIsNone(sent[(method, url)])

    def test_the_key_ring_and_key_rows_pass_only_with_get(self):
        for resource in (KEY_RING, KEY):
            url = f"{KMS}{resource}:getIamPolicy?options.requestedPolicyVersion=3"
            self.answers[("POST", url)] = self.answers.pop(("GET", url))
        code, _out, _err, summary = self.run_main()
        self.assertEqual(code, 1)
        self.assertIn("failed with HTTP 404", self.row(summary, "The key ring's policy"))
        self.assertIn("failed with HTTP 404", self.row(summary, "The key's policy"))


class SummaryTest(Case):
    def test_failure_summary_has_rows_list_and_one_annotation(self):
        self.put("GET", f"{IAM}projects/{PROJECT}/serviceAccounts", {"accounts": [{"email": REVIEWER}, {"email": CHECKER}, {"email": "a|b`c<d>\ne@x.com"}]})
        code, out, _, summary = self.run_main()
        self.assertEqual(code, 1)
        self.assertIn("failed, 1 of 15 checks", summary)
        self.assertEqual(sum(1 for l in summary.splitlines() if l.startswith("| ") and "|---" not in l and l != "| Check | Result | Details |"), 15)
        self.assertEqual(
            [l.split(" | ")[0][2:] for l in summary.splitlines() if l.startswith("| ") and "|---" not in l and l != "| Check | Result | Details |"],
            check.ROWS,
        )
        self.assertIn("a¦b'c‹d› e@x.com", summary)
        self.assertEqual(out.count("::error::The Google Cloud setup of the Play upload signing differs from the configuration: 1 checks failed. See the job summary."), 1)

    def test_values_are_cut_at_300_characters(self):
        self.put("GET", f"{IAM}projects/{PROJECT}/serviceAccounts", {"accounts": [{"email": REVIEWER}, {"email": CHECKER}, {"email": "x" * 500}]})
        _, _, _, summary = self.run_main()
        self.assertIn("x" * 299 + "…", summary)
        self.assertNotIn("x" * 300, summary)

    def test_auth_failed_or_skipped_makes_no_call(self):
        for outcome, text in (
            ("failure", "Google refused the check's token, so nothing was checked."),
            ("failure", "The service account play-signing-checker must exist and allow the check pool, which the last apply sets up."),
            ("skipped", "The step Get the federated Google credentials did not run (skipped), so nothing was checked."),
            ("", "did not run (no outcome)"),
        ):
            self.summary.unlink(missing_ok=True)
            code, out, _, summary = self.run_main(AUTH_OUTCOME=outcome)
            self.assertEqual(code, 1)
            self.assertIn(text, summary)
            self.assertIn(text, out)
            self.assertEqual(out.count("::error::"), 1)
            self.assertEqual(self.calls, [])
            self.assertEqual(self.tofu_calls(), [])

    def test_unexpected_exception(self):
        with unittest.mock.patch.object(check, "cmd_check", side_effect=RuntimeError("boom")):
            code, out, err, _ = self.run_main()
        self.assertEqual(code, 1)
        self.assertIn("::error::check-play-signing failed: boom", out)
        self.assertIn("Traceback", err)

    def test_usage(self):
        out, err = io.StringIO(), io.StringIO()
        with contextlib.redirect_stdout(out), contextlib.redirect_stderr(err):
            self.assertEqual(check.main(["check.py"], ENV), 1)


class ConfigurationTest(unittest.TestCase):
    """The repository's infra/play-signing/main.tf against the script's constants (design §6.8, §10.1)."""

    @classmethod
    def setUpClass(cls):
        cls.text = (ROOT / "infra/play-signing/main.tf").read_text()

    def block(self, kind, name):
        start = self.text.index(f'resource "{kind}" "{name}" {{')
        end = self.text.index("\n}\n", start)
        return self.text[start:end]

    def data(self, kind, name):
        start = self.text.index(f'data "{kind}" "{name}" {{')
        end = self.text.index("\n}\n", start)
        return self.text[start:end]

    def condition(self, name):
        found = re.search(r'attribute_condition = format\(\n\s*"((?:[^"\\]|\\.)*)",', self.block("google_iam_workload_identity_pool_provider", name))
        return found.group(1).replace('\\"', '"')

    def mapping(self, name):
        body = re.search(r"attribute_mapping = \{(.*?)\}", self.block("google_iam_workload_identity_pool_provider", name), re.S).group(1)
        return dict(re.findall(r'"([^"]+)"\s*=\s*"([^"]+)"', body))

    def test_conditions_and_mappings_equal_the_constants(self):
        self.assertEqual(self.condition("signing"), check.SIGNING_CONDITION)
        self.assertEqual(self.condition("check"), check.CHECK_CONDITION)
        self.assertEqual(self.mapping("signing"), check.SIGNING_MAPPING)
        self.assertEqual(self.mapping("check"), check.CHECK_MAPPING)

    def test_the_signing_condition_names_the_environment_play_signing(self):
        condition = self.condition("signing")
        self.assertIn('assertion.environment == "play-signing"', condition)
        self.assertNotIn(OLD_ENVIRONMENT, self.text)

    def test_the_checker_role_only_reads(self):
        body = self.block("google_project_iam_custom_role", "checker")
        permissions = re.findall(r'^\s+"([A-Za-z.]+)",$', body, re.M)
        self.assertEqual(len(permissions), 26)
        self.assertEqual(len(set(permissions)), 26)
        self.assertEqual(set(permissions), CHECKER_PERMISSIONS)
        self.assertNotIn("cloudkms.cryptoKeyVersions.useToSign", permissions)
        self.assertIn('role_id = "playSigningChecker"', body)
        for permission in permissions:
            self.assertNotIn(permission, check.KEY_FORBIDDEN + check.KEY_RING_FORBIDDEN + check.PROJECT_FORBIDDEN)

    def test_the_roles_are_bound_only_where_they_should_be(self):
        self.assertEqual(len(re.findall(r'resource "google_kms_key_ring_iam_member"', self.text)), 1)
        self.assertEqual(
            re.findall(r'resource "google_project_iam_member" "([a-z_]+)"', self.text),
            ["checker", "sink_writer", "reviewer"],
        )
        signing = self.block("google_kms_key_ring_iam_member", "signing")
        self.assertIn("google_project_iam_custom_role.signer.id", signing)
        self.assertIn("google_iam_workload_identity_pool.signing.name", signing)
        self.assertEqual(self.text.count("google_project_iam_custom_role.signer.id"), 1)
        checker = self.block("google_project_iam_member", "checker")
        self.assertIn("google_project_iam_custom_role.checker.id", checker)
        self.assertIn('"serviceAccount:${google_service_account.checker.email}"', checker)
        self.assertNotIn("google_iam_workload_identity_pool.check.name", checker)
        self.assertEqual(self.text.count("google_iam_workload_identity_pool.check.name"), 1)
        policy = self.data("google_iam_policy", "checker")
        self.assertIn("google_iam_workload_identity_pool.check.name", policy)
        self.assertEqual(re.findall(r'role\s+= "([^"]+)"', policy), [check.WORKLOAD_IDENTITY_USER])
        self.assertEqual(policy.count("binding {"), 1)
        self.assertEqual(len(re.findall(r'"principalSet://', policy)), 1)
        accounts = re.findall(r'resource "google_service_account" "([a-z_]+)"', self.text)
        self.assertEqual(accounts, ["reviewer", "checker"])
        self.assertIn(f'account_id   = "{check.REVIEWER_ACCOUNT_ID}"', self.block("google_service_account", "reviewer"))
        self.assertIn(f'account_id   = "{check.CHECKER_ACCOUNT_ID}"', self.block("google_service_account", "checker"))
        self.assertIn(
            "data.google_iam_policy.checker.policy_data", self.block("google_service_account_iam_policy", "checker")
        )
        self.assertNotIn('resource "google_service_account_iam_member"', self.text)
        self.assertNotIn('resource "google_service_account_iam_binding"', self.text)

    def test_the_reviewer_roles_equal_the_constant(self):
        found = re.search(r"reviewer_roles = \[(.*?)\]", self.text, re.S).group(1)
        self.assertEqual(re.findall(r'"([^"]+)"', found), check.REVIEWER_ROLES)

    def test_no_ignore_changes_and_the_address_only_in_the_channel(self):
        self.assertNotIn("ignore_changes", self.text)
        self.assertEqual(self.text.count("var.alert_email"), 1)
        self.assertIn("var.alert_email", self.block("google_monitoring_notification_channel", "email"))

    def test_the_alert_filters_escape_a_dot_with_one_backslash(self):
        # In the Logging query language "\\." is a literal backslash and any character: it matches no principal, so
        # alert A never fires and alert B fires for every signature of the signing pool. One backslash is the regex "\.".
        found = re.search(r'replace\("principal://[^"]*", "\.", "((?:[^"\\]|\\.)*)"\)', self.text)
        self.assertIsNotNone(found)
        replacement = found.group(1).replace("\\\\", "\\")  # HCL: two backslashes in a string are one
        self.assertEqual(replacement, "\\.")
        prefix = "principal://iam.googleapis.com/projects/1/locations/global/workloadIdentityPools/p/"
        regex = "^" + prefix.replace(".", replacement)
        self.assertTrue(re.match(regex, prefix + "subject/repo:o@1/r@2:environment:play-signing"))
        self.assertFalse(re.match(regex, prefix.replace("iam.googleapis", "iamXgoogleapis") + "subject/x"))

    def test_the_signature_log_equals_the_constants(self):
        bucket = self.block("google_logging_project_bucket_config", "signatures")
        self.assertIn(f'bucket_id      = "{check.SIGNATURE_LOG_ID}"', bucket)
        self.assertIn(f"retention_days = {check.SIGNATURE_LOG_DAYS}", bucket)
        self.assertIn('location       = "global"', bucket)
        self.assertNotIn("enable_analytics", bucket)
        sink = self.block("google_logging_project_sink", "signatures")
        self.assertIn(f'name                   = "{check.SIGNATURE_LOG_ID}"', sink)
        self.assertNotIn("exclusions", sink)
        found = re.search(r'filter\s+= "((?:[^"\\]|\\.)*)"', sink)
        filter_text = found.group(1).replace('\\"', '"').replace("${google_kms_crypto_key.upload.id}", "%s")
        self.assertEqual(filter_text, check.SIGNATURE_LOG_FILTER)
        self.assertEqual(self.text.count('resource "google_logging_project_sink"'), 1)
        writer = self.block("google_project_iam_member", "sink_writer")
        self.assertEqual(re.findall(r'"(roles/[A-Za-z.]+)"', writer), check.SINK_WRITER_ROLES)

class WorkflowTest(unittest.TestCase):
    """The workflow file, read as text (the standard library has no YAML parser; check-organisation-reads design §6)."""

    @classmethod
    def setUpClass(cls):
        cls.lines = (ROOT / ".github/workflows/check-play-signing.yml").read_text().splitlines()

    def test_the_triggers_are_the_hand_start_and_one_weekly_cron(self):
        start = self.lines.index("on:")
        block = []
        for line in self.lines[start:]:
            if block and not line.startswith(" "):
                break
            if line.strip():
                block.append(line)
        self.assertEqual(block, ["on:", "  workflow_dispatch:", "  schedule:", '    - cron: "38 4 * * 6"'])

    def test_a_scheduled_run_without_the_check_is_skipped(self):
        job = self.lines.index("  check:")
        self.assertEqual(
            self.lines[job + 1], "    if: ${{ github.event_name != 'schedule' || vars.PLAY_SIGNING_CHECK_PROVIDER != '' }}"
        )

    def test_the_token_step_impersonates_the_checkers_account(self):
        self.assertIn("          service_account: ${{ steps.settings.outputs.service_account }}", self.lines)
        self.assertIn("          token_format: access_token", self.lines)
        self.assertIn("          AUTH_TOKEN: ${{ steps.auth.outputs.access_token }}", self.lines)
        self.assertNotIn("auth_token", "\n".join(self.lines))


if __name__ == "__main__":
    unittest.main(verbosity=2)
