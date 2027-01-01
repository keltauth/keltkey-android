#!/usr/bin/env python3
"""Checks the Google Cloud setup of the Play upload signing (check-play-signing M1-M5, M10, T5-T8;
play-signing-organisation M19, M23, M24; check-organisation-reads M1-M13).

Two subcommands, run from the repository root by .github/workflows/check-play-signing.yml:
  settings  validates the run's ref and the repository variables; writes the job summary and annotations, and
            service_account= (the check's service account) to GITHUB_OUTPUT when that variable is set.
  check     validates them again, runs `tofu plan` (init, plan, show only; never apply) against the state in the bucket,
            asserts through Google Cloud's REST APIs what the plan cannot see, and writes the job summary.
Inputs (environment): GITHUB_REF, GITHUB_REPOSITORY, GITHUB_REPOSITORY_ID, GITHUB_SHA, HSM_PROVIDER, CHECK_PROVIDER,
KEY_RING, KEY, STATE_BUCKET, ORGANIZATION_DOMAIN; optional ORGANIZATION; for `check` also
AUTH_OUTCOME and AUTH_TOKEN, and TF_VAR_alert_email and TF_VAR_reviewer_token_creators, which only reach `tofu`;
GITHUB_STEP_SUMMARY and RUNNER_TEMP optional.
Standard library only. Exits 0 when everything passed, 1 when a check failed or an input is missing or malformed.
The token goes only into the Authorization header of the REST calls, never into a command line or an output.
"""

import json
import os
import re
import shutil
import subprocess
import sys
import tempfile
import traceback
import urllib.error
import urllib.request
from pathlib import Path

sys.dont_write_bytecode = True

MAIN_REF = "refs/heads/main"
ISSUER = "https://token.actions.githubusercontent.com"
ALGORITHM = "RSA_SIGN_PKCS1_4096_SHA256"
TERRAFORM_DIR = "infra/play-signing"
HTTP_TIMEOUT = 30
MAX_PAGES = 20
MAX_LISTED = 30
CUT = 300

# The expected conditions and mappings, written as the format() strings of infra/play-signing/main.tf; the test
# reads main.tf and fails when they differ (design §6.8).
SIGNING_CONDITION = (
    'assertion.repository_id == "%s" && assertion.environment == "play-signing" && assertion.job_workflow_ref == '
    '"%s/.github/workflows/prepare-play-hsm.yml@" + assertion.ref && (assertion.ref == "refs/heads/main" || '
    'assertion.ref.startsWith("refs/heads/diagnostic/"))'
)
SIGNING_MAPPING = {
    "google.subject": "assertion.sub",
    "attribute.repository_id": "assertion.repository_id",
    "attribute.environment": "assertion.environment",
    "attribute.job_workflow_ref": "assertion.job_workflow_ref",
    "attribute.ref": "assertion.ref",
}
CHECK_CONDITION = (
    'assertion.repository_id == "%s" && assertion.job_workflow_ref == '
    '"%s/.github/workflows/check-play-signing.yml@refs/heads/main"'
)
CHECK_MAPPING = {
    "google.subject": "assertion.sub",
    "attribute.repository_id": "assertion.repository_id",
    "attribute.job_workflow_ref": "assertion.job_workflow_ref",
}

# Rights the check's identity must not hold (design §6.9), by the resource the question is asked on.
KEY_FORBIDDEN = [
    "cloudkms.cryptoKeyVersions.useToSign",
    "cloudkms.cryptoKeyVersions.create",
    "cloudkms.cryptoKeyVersions.destroy",
    "cloudkms.cryptoKeyVersions.update",
    "cloudkms.cryptoKeyVersions.restore",
    "cloudkms.cryptoKeys.update",
    "cloudkms.cryptoKeys.setIamPolicy",
]
KEY_RING_FORBIDDEN = ["cloudkms.keyRings.setIamPolicy", "cloudkms.cryptoKeys.create"]
PROJECT_FORBIDDEN = [
    "resourcemanager.projects.setIamPolicy",
    "iam.workloadIdentityPoolProviders.update",
    "iam.workloadIdentityPoolProviders.create",
    "iam.workloadIdentityPoolProviders.delete",
    "iam.workloadIdentityPoolProviders.undelete",
    "iam.workloadIdentityPools.update",
    "iam.workloadIdentityPools.delete",
    "iam.workloadIdentityPools.undelete",
    "iam.serviceAccounts.create",
    "iam.serviceAccountKeys.create",
    "iam.roles.create",
    "iam.roles.update",
    "iam.roles.delete",
    "storage.buckets.update",
    "storage.buckets.setIamPolicy",
    "storage.objects.create",
    "storage.objects.delete",
    "serviceusage.services.disable",
    "monitoring.alertPolicies.create",
    "monitoring.alertPolicies.update",
    "monitoring.alertPolicies.delete",
    "monitoring.notificationChannels.create",
    "monitoring.notificationChannels.update",
    "monitoring.notificationChannels.delete",
    "logging.sinks.create",
    "logging.sinks.update",
    "logging.sinks.delete",
    "logging.exclusions.create",
]
SERVICE_ACCOUNT_FORBIDDEN = [
    "iam.serviceAccounts.getAccessToken",
    "iam.serviceAccounts.signBlob",
    "iam.serviceAccounts.signJwt",
    "iam.serviceAccounts.actAs",
    "iam.serviceAccounts.setIamPolicy",
    "iam.serviceAccounts.update",
    "iam.serviceAccounts.delete",
    "iam.serviceAccountKeys.create",
]

# The reviewer's service account and its four project roles; the test compares them with infra/play-signing/main.tf
# (play-signing-organisation M8, M11, M26).
REVIEWER_ACCOUNT_ID = "play-signing-reviewer"
TOKEN_CREATOR = "roles/iam.serviceAccountTokenCreator"
REVIEWER_ROLES = [
    "roles/iam.securityReviewer",
    "roles/cloudkms.viewer",
    "roles/logging.privateLogViewer",
    "roles/monitoring.viewer",
]

# The check's own service account (check-organisation-reads M12) and the organisation role it holds by hand-made
# binding; the test compares the account's constants with infra/play-signing/main.tf.
CHECKER_ACCOUNT_ID = "play-signing-checker"
WORKLOAD_IDENTITY_USER = "roles/iam.workloadIdentityUser"
ORGANIZATION_CHECKER_ROLE_ID = "playSigningOrganizationChecker"
ORGANIZATION_CHECKER_PERMISSIONS = [
    "resourcemanager.organizations.getIamPolicy",
    "orgpolicy.policy.get",
    "iam.roles.get",
]
ORGANIZATION_REVIEWER_ROLES = ["roles/iam.securityReviewer", "roles/orgpolicy.policyViewer"]
ORGANIZATION_ADMIN = "roles/resourcemanager.organizationAdmin"

# The log bucket and the sink for the data-access entries of the key (infra/play-signing/main.tf).
SIGNATURE_LOG_ID = "upload-signatures"
SIGNATURE_LOG_DAYS = 400
SIGNATURE_LOG_FILTER = (
    'log_id("cloudaudit.googleapis.com/data_access") AND protoPayload.serviceName="cloudkms.googleapis.com" '
    'AND protoPayload.resourceName=~"^%s(/|$)"'
)
SINK_WRITER_ROLES = ["roles/logging.logWriter", "roles/logging.bucketWriter"]
KEY_CONSTRAINTS = ["iam.disableServiceAccountKeyCreation", "iam.disableServiceAccountKeyUpload"]

PROVIDER_PATTERN = (
    r"projects/([0-9]{1,20})/locations/global/workloadIdentityPools/([a-z0-9-]{4,32})/providers/([a-z0-9-]{4,32})"
)
KEY_RING_PATTERN = r"projects/([a-z][a-z0-9-]{4,28}[a-z0-9])/locations/([a-z0-9-]+)/keyRings/([A-Za-z0-9_-]{1,63})"
REPOSITORY_PATTERN = r"[A-Za-z0-9-]+/[A-Za-z0-9._-]+"
DOMAIN_PATTERN = r"[a-z0-9]([a-z0-9-]*[a-z0-9])?(\.[a-z0-9]([a-z0-9-]*[a-z0-9])?)+"
ORGANIZATION_PATTERN = r"[0-9]{1,20}"

# variable (environment name) -> (repository variable, what it should be, the configuration's output)
VARIABLES = {
    "HSM_PROVIDER": ("PLAY_UPLOAD_HSM_PROVIDER", "a Workload Identity provider name", "workload_identity_provider"),
    "CHECK_PROVIDER": (
        "PLAY_SIGNING_CHECK_PROVIDER",
        "a Workload Identity provider name",
        "check_workload_identity_provider",
    ),
    "KEY_RING": ("PLAY_UPLOAD_HSM_KEY_RING", "a key ring name", "key_ring"),
    "KEY": ("PLAY_UPLOAD_HSM_KEY", "a key id", "key"),
    "STATE_BUCKET": ("PLAY_SIGNING_STATE_BUCKET", "a bucket name", "state_bucket"),
    "ORGANIZATION_DOMAIN": ("PLAY_SIGNING_ORGANIZATION_DOMAIN", "a domain in lower case", "organization_domain"),
}
PATTERNS = {
    "HSM_PROVIDER": PROVIDER_PATTERN,
    "CHECK_PROVIDER": PROVIDER_PATTERN,
    "KEY_RING": KEY_RING_PATTERN,
    "KEY": r"[A-Za-z0-9_-]{1,63}",
    "STATE_BUCKET": r"[a-z0-9][a-z0-9_-]{1,61}[a-z0-9]",
    "ORGANIZATION_DOMAIN": DOMAIN_PATTERN,
}

ROWS = [
    "The settings",
    "No changes pending (`tofu plan`)",
    "The project's organisation",
    "The organisation's IAM policy",
    "The organisation policies",
    "The HSM key",
    "The keys of the key ring",
    "The key ring's policy",
    "The key's policy",
    "The project's policy",
    "The project's service accounts",
    "The signing pool `play-signing`",
    "The check pool `github-check`",
    "The check's own rights",
    "The signature log",
]


class CheckError(Exception):
    """An input is missing or malformed; the message is the whole reason."""


class ApiError(Exception):
    """A call to Google failed; the message is the reason of the row. `status` is the HTTP status, None otherwise."""

    def __init__(self, message, status=None):
        super().__init__(message)
        self.status = status


def clean(value, limit=CUT):
    """A value from Google or a variable, safe for a table cell and an annotation, at most `limit` characters."""
    text = " ".join(str(value).split())
    for char, replacement in (("|", "¦"), ("`", "'"), ("<", "‹"), (">", "›")):
        text = text.replace(char, replacement)
    return text if len(text) <= limit else text[: limit - 1] + "…"


def q(value):
    return f"`{clean(value)}`"


# ---------------------------------------------------------------- settings


def read_settings(env):
    """Returns (values, problems). A wrong ref is the only problem when it is wrong; nothing else is looked at."""
    ref = env.get("GITHUB_REF", "")
    if ref != MAIN_REF:
        return None, [
            f"Start check-play-signing on main: Google accepts the check's token only from main, and this run is on "
            f"{clean(ref) or 'no ref'}."
        ]
    problems = []
    values = {}
    repository = env.get("GITHUB_REPOSITORY", "")
    if re.fullmatch(REPOSITORY_PATTERN, repository):
        values["github_repository"] = repository
    else:
        problems.append(f"GITHUB_REPOSITORY is not owner/name: {clean(repository)}.")
    repository_id = env.get("GITHUB_REPOSITORY_ID", "")
    if re.fullmatch(r"[0-9]+", repository_id):
        values["github_repository_id"] = repository_id
    else:
        problems.append(f"GITHUB_REPOSITORY_ID is not a number: {clean(repository_id)}.")
    matches = {}
    for name, (variable, what, output) in VARIABLES.items():
        value = env.get(name, "")
        if not value:
            problems.append(
                f"The repository variable {variable} is not set. The check is optional; to use it, set it as "
                "TECHNICAL.md, Checking the Google Cloud setup, says."
            )
            continue
        match = re.fullmatch(PATTERNS[name], value)
        if not match:
            problems.append(f"The repository variable {variable} is not {what}: {clean(value)}. Set it to the output {output} of the configuration.")
            continue
        matches[name] = match
    if "HSM_PROVIDER" in matches:
        number, pool, provider = matches["HSM_PROVIDER"].groups()
        values.update(project_number=number, pool_id=pool, provider_id=provider)
    if "CHECK_PROVIDER" in matches:
        number, pool, provider = matches["CHECK_PROVIDER"].groups()
        values.update(check_pool_id=pool, check_provider_id=provider)
        signing = matches.get("HSM_PROVIDER")
        if signing and (pool == signing.group(2) or number != signing.group(1)):
            problems.append(
                "PLAY_SIGNING_CHECK_PROVIDER must name the check pool's provider (output "
                "check_workload_identity_provider), in the project of PLAY_UPLOAD_HSM_PROVIDER."
            )
    if "KEY_RING" in matches:
        project_id, location, key_ring = matches["KEY_RING"].groups()
        values.update(project_id=project_id, location=location, key_ring=key_ring, key_ring_name=matches["KEY_RING"].group(0))
    if "KEY" in matches:
        values["key"] = matches["KEY"].group(0)
    if "STATE_BUCKET" in matches:
        values["state_bucket"] = matches["STATE_BUCKET"].group(0)
    if "ORGANIZATION_DOMAIN" in matches:
        values["organization_domain"] = matches["ORGANIZATION_DOMAIN"].group(0)
    organization = env.get("ORGANIZATION", "")
    if organization and not re.fullmatch(ORGANIZATION_PATTERN, organization):
        problems.append(
            f"The repository variable PLAY_SIGNING_ORGANIZATION is not an organisation id: {clean(organization)}. Set it "
            "to the organisation's number, as gcloud organizations list shows it, or delete it for a project without an "
            "organisation."
        )
    values["organization"] = organization
    return (None if problems else values), problems


def write_summary(text):
    path = os.environ.get("GITHUB_STEP_SUMMARY")
    if path:
        with open(path, "a", encoding="utf-8") as handle:
            handle.write(text)


def refuse(problems):
    """Summary and one annotation for inputs that stop the run before anything is checked."""
    write_summary("## Google Cloud setup of the Play upload signing: not checked\n\n" + "\n".join(f"- {p}" for p in problems) + "\n")
    print("::error::" + " ".join(problems))
    return 1


def cmd_settings(env):
    values, problems = read_settings(env)
    if problems:
        return refuse(problems)
    print("The settings are valid.")
    write_summary("The settings are valid.\n")
    output = env.get("GITHUB_OUTPUT")
    if output:
        with open(output, "a", encoding="utf-8") as handle:
            handle.write(f"service_account={checker_email(values)}\n")
    return 0


# ---------------------------------------------------------------- Google's REST APIs


def http(method, url, token, body=None):
    """The one HTTP function (the test replaces it): returns (status, parsed JSON or None); no retry."""
    data = None if body is None else json.dumps(body).encode()
    headers = {"Authorization": f"Bearer {token}", "Accept": "application/json"}
    if data is not None:
        headers["Content-Type"] = "application/json"
    request = urllib.request.Request(url, data=data, headers=headers, method=method)
    try:
        with urllib.request.urlopen(request, timeout=HTTP_TIMEOUT) as response:
            status, raw = response.status, response.read()
    except urllib.error.HTTPError as error:
        status, raw = error.code, error.read()
    try:
        return status, json.loads(raw) if raw else {}
    except ValueError:
        return status, None


class Api:
    def __init__(self, token):
        self.token = token

    def call(self, method, url, body=None):
        try:
            status, data = http(method, url, self.token, body)
        except (OSError, ValueError) as error:
            raise ApiError(f"{method} {clean(url)} failed: {clean(error)}") from None
        if not 200 <= status < 300:
            message = ""
            if isinstance(data, dict) and isinstance(data.get("error"), dict):
                message = data["error"].get("message", "")
            raise ApiError(f"{method} {clean(url)} failed with HTTP {status}: {clean(message)}", status)
        if not isinstance(data, dict):
            raise ApiError(f"{method} {clean(url)} answered with something other than a JSON object")
        return data

    def get(self, url):
        return self.call("GET", url)

    def post(self, url, body=None):
        return self.call("POST", url, {} if body is None else body)

    def pages(self, url, field):
        """All entries of a list call, following nextPageToken; a 21st page is a reason."""
        items = []
        token = None
        for _ in range(MAX_PAGES):
            separator = "&" if "?" in url else "?"
            page = self.get(url + (f"{separator}pageToken={token}" if token else ""))
            items.extend(page.get(field, []))
            token = page.get("nextPageToken")
            if not token:
                return items
        raise ApiError(f"GET {clean(url)} lists more than {MAX_PAGES} pages")


KMS = "https://cloudkms.googleapis.com/v1/"
RESOURCE_MANAGER = "https://cloudresourcemanager.googleapis.com/v1/projects/"
IAM = "https://iam.googleapis.com/v1/"
STORAGE = "https://storage.googleapis.com/storage/v1/b/"
POLICY_V3 = "options.requestedPolicyVersion=3"
LOGGING = "https://logging.googleapis.com/v2/"
ORGANIZATIONS = "https://cloudresourcemanager.googleapis.com/v1/organizations/"
ORG_POLICY = "https://orgpolicy.googleapis.com/v2/"


def key_path(cfg):
    return f"{cfg['key_ring_name']}/cryptoKeys/{cfg['key']}"


def pools_path(cfg):
    return f"projects/{cfg['project_number']}/locations/global/workloadIdentityPools"


def check_principal(cfg):
    return (
        f"principalSet://iam.googleapis.com/{pools_path(cfg)}/{cfg['check_pool_id']}"
        f"/attribute.repository_id/{cfg['github_repository_id']}"
    )


def signing_principal(cfg):
    return (
        f"principalSet://iam.googleapis.com/{pools_path(cfg)}/{cfg['pool_id']}"
        f"/attribute.repository_id/{cfg['github_repository_id']}"
    )


def member_type(member):
    """The kind of a member, never the member itself: a person's address does not reach the log (M5)."""
    parts = member.split(":")
    if member in ("allUsers", "allAuthenticatedUsers"):
        return member
    if parts[0] == "deleted" and len(parts) > 1:
        return "deleted:" + parts[1]
    return parts[0]


# ---------------------------------------------------------------- the assertions; each returns (reasons, detail)


def assert_organisation(project, cfg):
    """The project's parent against PLAY_SIGNING_ORGANIZATION; (reasons, detail)."""
    expected = cfg["organization"]
    parent = project.get("parent") or {}
    kind, parent_id = clean(parent.get("type", "")), clean(parent.get("id", ""))
    if not expected:
        if not parent:
            return [], "in no organisation"
        return [f"the project lies in the {kind} {parent_id}, but PLAY_SIGNING_ORGANIZATION is not set: set it to the organisation's id"], ""
    if not parent:
        return [f"the project lies in no organisation, not in {clean(expected)}"], ""
    if kind == "folder":
        return [f"the project lies in the folder {parent_id}, not directly in the organisation {clean(expected)}"], ""
    if kind != "organization" or parent_id != expected:
        return [f"the project lies in the organisation {parent_id}, not in {clean(expected)}"], ""
    return [], f"in the organisation {q(expected)}"


def assert_key(api, cfg):
    reasons = []
    key = api.get(KMS + key_path(cfg))
    template = key.get("versionTemplate", {})
    if key.get("purpose") != "ASYMMETRIC_SIGN":
        reasons.append(f"the key's purpose is {clean(key.get('purpose'))}, not ASYMMETRIC_SIGN")
    if template.get("protectionLevel") != "HSM":
        reasons.append(f"the key's protection level is {clean(template.get('protectionLevel'))}, not HSM")
    if template.get("algorithm") != ALGORITHM:
        reasons.append(f"the key's algorithm is {clean(template.get('algorithm'))}, not {ALGORITHM}")
    if key.get("importOnly"):
        reasons.append("the key is import-only")
    versions = api.pages(f"{KMS}{key_path(cfg)}/cryptoKeyVersions?view=FULL", "cryptoKeyVersions")
    enabled = [v for v in versions if v.get("state") == "ENABLED"]
    if len(enabled) != 1:
        reasons.append(f"the key has {len(enabled)} enabled versions, not one")
    for version in versions:
        name = clean(version.get("name", "").rsplit("/", 1)[-1])
        state = version.get("state")
        if state not in ("ENABLED", "DISABLED", "DESTROY_SCHEDULED", "DESTROYED"):
            reasons.append(f"version {name} is in state {clean(state)}")
        if version.get("protectionLevel") != "HSM":
            reasons.append(f"version {name} has protection level {clean(version.get('protectionLevel'))}, not HSM")
        if version.get("importJob"):
            reasons.append(f"version {name} was imported (import job {clean(version.get('importJob'))})")
        if state == "ENABLED":
            if version.get("algorithm") != ALGORITHM:
                reasons.append(f"version {name} has algorithm {clean(version.get('algorithm'))}, not {ALGORITHM}")
            if not version.get("attestation"):
                reasons.append(f"version {name} has no HSM attestation")
    return reasons, f"{q(cfg['key'])}: HSM, {ALGORITHM}, one enabled version, generated in the HSM"


def assert_key_ring_keys(api, cfg):
    keys = api.pages(f"{KMS}{cfg['key_ring_name']}/cryptoKeys", "cryptoKeys")
    names = sorted(k.get("name", "") for k in keys)
    expected = key_path(cfg)
    reasons = []
    if names != [expected]:
        reasons.append(f"the key ring holds {len(names)} keys, not only {clean(cfg['key'])}: " + (", ".join(clean(n.rsplit("/", 1)[-1]) for n in names) or "none"))
    return reasons, f"only {q(cfg['key'])}"


def assert_key_ring_policy(api, cfg):
    policy = api.get(f"{KMS}{cfg['key_ring_name']}:getIamPolicy?{POLICY_V3}")
    bindings = policy.get("bindings", [])
    role = f"projects/{cfg['project_id']}/roles/playUploadSigner"
    reasons = []
    if len(bindings) != 1:
        reasons.append(f"the key ring has {len(bindings)} bindings, not one: " + ", ".join(clean(b.get("role")) for b in bindings))
    for binding in bindings:
        if binding.get("role") != role:
            reasons.append(f"the key ring has a binding for the role {clean(binding.get('role'))}, not {clean(role)}")
        if binding.get("condition"):
            reasons.append(f"the binding for {clean(binding.get('role'))} is conditional")
        extra = [m for m in binding.get("members", []) if m != signing_principal(cfg)]
        if extra or not binding.get("members"):
            reasons.append(
                f"the binding for {clean(binding.get('role'))} does not hold only the signing pool's principal set; other members: "
                + (", ".join(clean(member_type(m)) if not m.startswith("serviceAccount:") else clean(m) for m in extra) or "none")
            )
    return reasons, f"only `playUploadSigner` for the signing pool"


def assert_key_policy(api, cfg):
    policy = api.get(f"{KMS}{key_path(cfg)}:getIamPolicy?{POLICY_V3}")
    reasons = []
    for binding in policy.get("bindings", []):
        kinds = ", ".join(clean(member_type(m)) for m in binding.get("members", []))
        reasons.append(f"the key has a binding for {clean(binding.get('role'))} ({kinds})")
    return reasons, "no binding"


def reviewer_email(cfg):
    return f"{REVIEWER_ACCOUNT_ID}@{cfg['project_id']}.iam.gserviceaccount.com"


def checker_email(cfg):
    return f"{CHECKER_ACCOUNT_ID}@{cfg['project_id']}.iam.gserviceaccount.com"


def in_domain(member, cfg):
    return member.lower().endswith("@" + cfg["organization_domain"])


def assert_project_policy(api, cfg):
    policy = api.post(f"{RESOURCE_MANAGER}{cfg['project_id']}:getIamPolicy", {"options": {"requestedPolicyVersion": 3}})
    number = cfg["project_number"]
    checker_role = f"projects/{cfg['project_id']}/roles/playSigningChecker"
    kms_agent = f"serviceAccount:service-{number}@gcp-sa-cloudkms.iam.gserviceaccount.com"
    cloud_services = f"serviceAccount:{number}@cloudservices.gserviceaccount.com"
    monitoring_agent = f"serviceAccount:service-{number}@gcp-sa-monitoring-notification.iam.gserviceaccount.com"
    logging_agent = f"serviceAccount:service-{number}@gcp-sa-logging.iam.gserviceaccount.com"
    reviewer = f"serviceAccount:{reviewer_email(cfg)}"
    checker = f"serviceAccount:{checker_email(cfg)}"
    reasons = []
    owners = agents = checkers = 0
    foreign_owner = False
    reviewer_roles = set()
    sink_writer_roles = set()
    sink_writer = re.compile(rf"serviceAccount:p{number}-[0-9]+@gcp-sa-logging\.iam\.gserviceaccount\.com")
    for binding in policy.get("bindings", []):
        role = binding.get("role", "")
        if binding.get("condition"):
            reasons.append(f"the binding for {clean(role)} is conditional")
        for member in binding.get("members", []):
            if role == "roles/owner" and member.startswith("user:"):
                owners += 1
                foreign_owner = foreign_owner or not in_domain(member, cfg)
            elif role == "roles/cloudkms.serviceAgent" and member == kms_agent:
                agents += 1
            elif role == "roles/editor" and member == cloud_services:
                agents += 1
            elif role == "roles/monitoring.notificationServiceAgent" and member == monitoring_agent:
                agents += 1
            elif role == "roles/logging.serviceAgent" and member == logging_agent:
                agents += 1
            elif role in SINK_WRITER_ROLES and sink_writer.fullmatch(member):
                sink_writer_roles.add(role)
            elif role == checker_role and member == checker:
                checkers += 1
            elif member == reviewer and role in REVIEWER_ROLES:
                reviewer_roles.add(role)
            elif member == reviewer:
                reasons.append(f"the reviewer's service account holds the role {clean(role)}, which is not one of its four roles")
            elif member.startswith("serviceAccount:"):
                reasons.append(f"the role {clean(role)} is granted to the service account {clean(member)}")
            else:
                reasons.append(f"the role {clean(role)} is granted to a member of type {clean(member_type(member))}")
    if owners != 1:
        reasons.append(f"the project has {owners} owners that are user accounts, not one")
    if foreign_owner:
        reasons.append("the project's owner is not an account of the organisation's domain")
    if checkers != 1:
        reasons.append("the check's service account does not hold playSigningChecker")
    for role in REVIEWER_ROLES:
        if role not in reviewer_roles:
            reasons.append(f"the reviewer's service account lacks the role {role}")
    for role in SINK_WRITER_ROLES:
        if role not in sink_writer_roles:
            reasons.append(f"the signature log sink's writer lacks the role {role}")
    configs = [c for c in policy.get("auditConfigs", []) if c.get("service") == "cloudkms.googleapis.com"]
    if len(configs) != 1:
        reasons.append(f"the project has {len(configs)} audit configurations for cloudkms.googleapis.com, not one")
    else:
        entries = configs[0].get("auditLogConfigs", [])
        types = sorted(e.get("logType", "") for e in entries)
        if types != ["DATA_READ", "DATA_WRITE"]:
            reasons.append("the Cloud KMS audit log types are " + (", ".join(clean(t) for t in types) or "none") + ", not DATA_READ and DATA_WRITE")
        if any(e.get("exemptedMembers") for e in entries):
            reasons.append("the Cloud KMS audit configuration exempts members")
    return reasons, (
        f"one owner (a user account of the organisation's domain), {agents} service agents, `playSigningChecker` for "
        f"the check's service account, the reviewer's four roles, the signature log sink's writer; KMS audit logs DATA_READ, DATA_WRITE"
    )


def assert_service_accounts(api, cfg):
    reviewer, checker = reviewer_email(cfg), checker_email(cfg)
    account_url = f"{IAM}projects/{cfg['project_id']}/serviceAccounts"
    accounts = api.pages(account_url, "accounts")
    reasons = []
    found = {a.get("email"): a for a in accounts}
    if len(accounts) != len([a for a in accounts if a.get("email") in (reviewer, checker)]):
        reasons.append(
            f"the project has {len(accounts)} service accounts, not only {clean(reviewer)} and {clean(checker)}: "
            + ", ".join(clean(a.get("email")) for a in accounts)
        )
    present = []
    for email in (reviewer, checker):
        if email not in found:
            reasons.append(f"the project has no service account {clean(email)}")
            continue
        present.append(email)
        if found[email].get("disabled"):
            reasons.append(f"the service account {clean(email)} is disabled")
        keys = api.get(f"{account_url}/{email}/keys?keyTypes=USER_MANAGED").get("keys", [])
        if keys:
            reasons.append(f"the service account {clean(email)} has {len(keys)} user-managed keys")
        policy = api.post(f"{account_url}/{email}:getIamPolicy", {"options": {"requestedPolicyVersion": 3}})
        if email == reviewer:
            reasons.extend(reviewer_policy_reasons(policy, email, cfg))
        else:
            reasons.extend(checker_policy_reasons(policy, email, cfg))
    return reasons, (
        "the reviewer's and the check's: enabled, no key; the reviewer's tokens only for accounts of the organisation's "
        "domain, the check's only for the check pool"
    )


def reviewer_policy_reasons(policy, email, cfg):
    reasons = []
    creators = 0
    for binding in policy.get("bindings", []):
        role = binding.get("role", "")
        if role != TOKEN_CREATOR:
            reasons.append(f"the service account {clean(email)} has a binding for the role {clean(role)}, not only {TOKEN_CREATOR}")
        if binding.get("condition"):
            reasons.append(f"a binding on the service account {clean(email)} is conditional")
        if role != TOKEN_CREATOR:
            continue
        for member in binding.get("members", []):
            creators += 1
            if not member.startswith("user:"):
                reasons.append(f"a token creator of {clean(email)} is a member of type {clean(member_type(member))}, not a user")
            elif not in_domain(member, cfg):
                reasons.append(f"a token creator of {clean(email)} is not an account of the organisation's domain")
    if creators == 0:
        reasons.append(f"the service account {clean(email)} has no token creator")
    return reasons


def checker_policy_reasons(policy, email, cfg):
    reasons = []
    impersonators = 0
    for binding in policy.get("bindings", []):
        role = binding.get("role", "")
        if role != WORKLOAD_IDENTITY_USER:
            reasons.append(f"the service account {clean(email)} has a binding for the role {clean(role)}, not only {WORKLOAD_IDENTITY_USER}")
        if binding.get("condition"):
            reasons.append(f"a binding on the service account {clean(email)} is conditional")
        if role != WORKLOAD_IDENTITY_USER:
            continue
        for member in binding.get("members", []):
            impersonators += 1
            if member != check_principal(cfg):
                reasons.append(
                    f"a member of type {clean(member_type(member))} may impersonate {clean(email)}, not only the check pool's principal set"
                )
    if impersonators == 0:
        reasons.append(f"nothing allows the check pool's principal set to impersonate {clean(email)}")
    return reasons


def organisation_call(api, method, url, permission, body=None):
    """A call of the organisation role; a 403 names the permission the check's service account needs."""
    try:
        return api.call(method, url, body)
    except ApiError as error:
        if error.status == 403:
            raise ApiError(
                f"{error}; the check's service account needs {permission} at the organisation: the maintainer's steps in "
                "TECHNICAL.md, Checking the Google Cloud setup",
                403,
            ) from None
        raise


def organisation_role(cfg):
    return f"organizations/{cfg['organization']}/roles/{ORGANIZATION_CHECKER_ROLE_ID}"


def assert_organisation_policy(api, cfg):
    policy = organisation_call(
        api, "POST", f"{ORGANIZATIONS}{cfg['organization']}:getIamPolicy", "resourcemanager.organizations.getIamPolicy",
        {"options": {"requestedPolicyVersion": 3}},
    )
    reviewer = f"serviceAccount:{reviewer_email(cfg)}"
    checker = f"serviceAccount:{checker_email(cfg)}"
    role_of_checker = organisation_role(cfg)
    reasons = []
    admins = 0
    foreign_admin = False
    reviewer_roles = set()
    checkers = 0
    for binding in policy.get("bindings", []):
        role = binding.get("role", "")
        if binding.get("condition"):
            reasons.append(f"the binding for {clean(role)} is conditional")
        for member in binding.get("members", []):
            if role == ORGANIZATION_ADMIN and member.startswith("user:"):
                admins += 1
                foreign_admin = foreign_admin or not in_domain(member, cfg)
            elif role in ORGANIZATION_REVIEWER_ROLES and member == reviewer:
                reviewer_roles.add(role)
            elif role == role_of_checker and member == checker:
                checkers += 1
            elif member == reviewer:
                reasons.append(f"the reviewer's service account holds the role {clean(role)} at the organisation, which is not one of its two roles")
            elif member.startswith("serviceAccount:"):
                reasons.append(f"the role {clean(role)} is granted to the service account {clean(member[len('serviceAccount:'):])}")
            else:
                reasons.append(f"the role {clean(role)} is granted to a member of type {clean(member_type(member))}")
    if admins != 1:
        reasons.append(f"{ORGANIZATION_ADMIN} has {admins} user members, not one")
    if foreign_admin:
        reasons.append("the organisation's Organization Administrator is not an account of the organisation's domain")
    for role in ORGANIZATION_REVIEWER_ROLES:
        if role not in reviewer_roles:
            reasons.append(f"the reviewer's service account lacks the role {role} at the organisation")
    if checkers != 1:
        reasons.append(f"the check's service account does not hold {ORGANIZATION_CHECKER_ROLE_ID} at the organisation")
    return reasons, (
        "the super admin (a user account of the organisation's domain), the reviewer's two roles, "
        "`playSigningOrganizationChecker` for the check's service account"
    )


def constraint_enforced(policy):
    rules = (policy.get("spec") or {}).get("rules") or []
    if any(rule.get("enforce") is False for rule in rules):
        return False
    return any(rule.get("enforce") is True and not rule.get("condition") for rule in rules)


def assert_organisation_policies(api, cfg):
    reasons = []
    for constraint in KEY_CONSTRAINTS:
        url = f"{ORG_POLICY}projects/{cfg['project_number']}/policies/{constraint}:getEffectivePolicy"
        try:
            policy = organisation_call(api, "GET", url, "orgpolicy.policy.get")
        except ApiError as error:
            reasons.append(str(error))
            continue
        if not constraint_enforced(policy):
            reasons.append(f"{constraint} is not enforced for the project")
    return reasons, "`iam.disableServiceAccountKeyCreation` and `iam.disableServiceAccountKeyUpload` enforced"


def assert_pool(api, cfg, pool_id, provider_id, condition, mapping):
    reasons = []
    pool_url = f"{IAM}{pools_path(cfg)}/{pool_id}"
    pool = api.get(pool_url)
    if pool.get("state") != "ACTIVE":
        reasons.append(f"the pool is {clean(pool.get('state'))}, not ACTIVE")
    if pool.get("disabled"):
        reasons.append("the pool is disabled")
    providers = api.pages(f"{pool_url}/providers", "workloadIdentityPoolProviders")
    if len(providers) != 1:
        reasons.append(f"the pool has {len(providers)} providers, not one: " + (", ".join(clean(p.get("name", "").rsplit("/", 1)[-1]) for p in providers) or "none"))
    for provider in providers:
        name = clean(provider.get("name", "").rsplit("/", 1)[-1])
        if name != provider_id:
            reasons.append(f"provider {name} is not the expected {clean(provider_id)}")
        if provider.get("state") != "ACTIVE":
            reasons.append(f"provider {name} is {clean(provider.get('state'))}, not ACTIVE")
        if provider.get("disabled"):
            reasons.append(f"provider {name} is disabled")
        oidc = provider.get("oidc", {})
        if oidc.get("issuerUri") != ISSUER:
            reasons.append(f"provider {name} has the issuer {clean(oidc.get('issuerUri'))}, not {ISSUER}")
        if oidc.get("jwksJson"):
            reasons.append(f"provider {name} has jwksJson")
        if oidc.get("allowedAudiences"):
            reasons.append(f"provider {name} has allowedAudiences")
        extra = sorted(set(oidc) - {"issuerUri", "jwksJson", "allowedAudiences"})
        if extra:
            reasons.append(f"provider {name} has the extra keys " + ", ".join(clean(k) for k in extra) + " in oidc")
        if provider.get("attributeMapping") != mapping:
            reasons.append(f"provider {name} has a different attribute mapping: {clean(json.dumps(provider.get('attributeMapping'), sort_keys=True))}")
        if provider.get("attributeCondition") != condition:
            reasons.append(f"provider {name} has a different attribute condition: {clean(provider.get('attributeCondition'))}")
    return reasons, f"one provider {q(provider_id)} with the expected condition and mapping"


def assert_signing_pool(api, cfg):
    condition = SIGNING_CONDITION % (cfg["github_repository_id"], cfg["github_repository"])
    return assert_pool(api, cfg, cfg["pool_id"], cfg["provider_id"], condition, SIGNING_MAPPING)


def assert_check_pool(api, cfg):
    condition = CHECK_CONDITION % (cfg["github_repository_id"], cfg["github_repository"])
    return assert_pool(api, cfg, cfg["check_pool_id"], cfg["check_provider_id"], condition, CHECK_MAPPING)


def assert_own_rights(api, cfg):
    reasons = []
    targets = [
        (f"{KMS}{key_path(cfg)}:testIamPermissions", KEY_FORBIDDEN),
        (f"{KMS}{cfg['key_ring_name']}:testIamPermissions", KEY_RING_FORBIDDEN),
        (f"{RESOURCE_MANAGER}{cfg['project_id']}:testIamPermissions", PROJECT_FORBIDDEN),
        (f"{IAM}projects/-/serviceAccounts/{reviewer_email(cfg)}:testIamPermissions", SERVICE_ACCOUNT_FORBIDDEN),
        (f"{IAM}projects/-/serviceAccounts/{checker_email(cfg)}:testIamPermissions", SERVICE_ACCOUNT_FORBIDDEN),
    ]
    for url, forbidden in targets:
        try:
            granted = api.post(url, {"permissions": forbidden}).get("permissions", [])
        except ApiError as error:
            reasons.append(str(error))
            continue
        for permission in granted:
            reasons.append(f"the check's identity holds {clean(permission)}")
    if not cfg["organization"]:
        return reasons, "no right to sign or change; the organisation skipped, no organisation"
    try:
        role = organisation_call(api, "GET", f"{IAM}{organisation_role(cfg)}", "iam.roles.get")
    except ApiError as error:
        reasons.append(str(error))
    else:
        held = set(role.get("includedPermissions", []))
        wanted = set(ORGANIZATION_CHECKER_PERMISSIONS)
        for permission in sorted(held - wanted):
            reasons.append(f"the organisation role {ORGANIZATION_CHECKER_ROLE_ID} holds {clean(permission)}, which is not one of its three")
        for permission in sorted(wanted - held):
            reasons.append(f"the organisation role {ORGANIZATION_CHECKER_ROLE_ID} lacks {permission}")
        if role.get("deleted"):
            reasons.append(f"the organisation role {ORGANIZATION_CHECKER_ROLE_ID} is deleted")
    return reasons, "no right to sign or change"


def assert_signature_log(api, cfg):
    project = cfg["project_id"]
    bucket = api.get(f"{LOGGING}projects/{project}/locations/global/buckets/{SIGNATURE_LOG_ID}")
    sink = api.get(f"{LOGGING}projects/{project}/sinks/{SIGNATURE_LOG_ID}")
    reasons = []
    if bucket.get("retentionDays") != SIGNATURE_LOG_DAYS:
        reasons.append(f"the bucket keeps entries {clean(bucket.get('retentionDays'))} days, not {SIGNATURE_LOG_DAYS}")
    if not bucket.get("locked"):
        reasons.append("the bucket is not locked")
    if bucket.get("lifecycleState", "ACTIVE") != "ACTIVE":
        reasons.append(f"the bucket is in state {clean(bucket.get('lifecycleState'))}")
    destination = f"logging.googleapis.com/projects/{project}/locations/global/buckets/{SIGNATURE_LOG_ID}"
    if sink.get("destination") != destination:
        reasons.append(f"the sink's destination is {clean(sink.get('destination'))}, not {destination}")
    expected = SIGNATURE_LOG_FILTER % key_path(cfg)
    if sink.get("filter") != expected:
        reasons.append(f"the sink's filter is {clean(sink.get('filter'))}, not {clean(expected)}")
    if sink.get("disabled"):
        reasons.append("the sink is disabled")
    if sink.get("exclusions"):
        reasons.append("the sink has exclusions")
    return reasons, f"{q(SIGNATURE_LOG_ID)}: {SIGNATURE_LOG_DAYS} days, locked; the sink routes the key's data-access entries to it"


def run_assertion(function, api, cfg):
    """(reasons, detail); an HTTP failure is the row's reason, and the other rows still run."""
    try:
        return function(api, cfg)
    except ApiError as error:
        return [str(error)], ""


# ---------------------------------------------------------------- the plan


def tail(text, lines=20):
    return " / ".join(clean(line) for line in text.strip().splitlines()[-lines:]) or "no output"


def run_tool(arguments, env, timeout, stdout=subprocess.PIPE):
    return subprocess.run(
        ["tofu", *arguments], cwd=TERRAFORM_DIR, env=env, stdout=stdout, stderr=subprocess.PIPE, text=True, timeout=timeout
    )


def pending_changes(plan_json):
    pending = []
    for change in plan_json.get("resource_changes", []):
        actions = change.get("change", {}).get("actions", [])
        if actions not in (["no-op"], ["read"]):
            pending.append(f"{change.get('address')}: {','.join(actions)}")
    for name, change in plan_json.get("output_changes", {}).items():
        actions = change.get("actions", [])
        if actions != ["no-op"]:
            pending.append(f"output {name}: {','.join(actions)}")
    return pending


def run_plan(cfg, location, token):
    """(reasons, pending list). Standard output of `plan` goes to a file only; `show -json` is parsed, not printed."""
    for name, secret in (("TF_VAR_alert_email", "PLAY_SIGNING_ALERT_EMAIL"), ("TF_VAR_reviewer_token_creators", "PLAY_SIGNING_REVIEWER_TOKEN_CREATORS")):
        if not os.environ.get(name):
            return [
                f"the repository secret {secret} is not set, so the plan did not run: set it as TECHNICAL.md, "
                "Checking the Google Cloud setup, says"
            ], []
    if shutil.which("tofu") is None:
        return ["tofu was not found: the step Set up OpenTofu failed"], []
    env = {k: v for k, v in os.environ.items() if k != "AUTH_TOKEN"}
    env.update(TF_IN_AUTOMATION="1", TF_INPUT="0")
    for name in (
        "project_id", "location", "key_ring", "key", "state_bucket", "github_repository", "github_repository_id",
        "pool_id", "provider_id", "check_pool_id", "check_provider_id",
        "organization_domain",
    ):
        env[f"TF_VAR_{name}"] = cfg[name]
    env["TF_VAR_state_bucket_location"] = location
    temp = Path(os.environ.get("RUNNER_TEMP") or tempfile.gettempdir())
    plan_file = temp / "check-play-signing.tfplan"
    plan_text = temp / "check-play-signing.plan.txt"
    try:
        result = run_tool(["init", "-input=false", "-lockfile=readonly", f"-backend-config=bucket={cfg['state_bucket']}"], env, 300)
        if result.returncode != 0:
            return [f"tofu init failed (exit {result.returncode}): {tail(result.stderr)}"], []
        with open(plan_text, "w", encoding="utf-8") as handle:
            result = run_tool(
                ["plan", "-input=false", "-lock=false", "-detailed-exitcode", "-no-color", f"-out={plan_file}"],
                env, 600, stdout=handle,
            )
        if result.returncode == 0:
            return [], []
        if result.returncode != 2:
            return [f"tofu plan failed (exit {result.returncode}): {tail(result.stderr)}"], []
        shown = run_tool(["show", "-json", str(plan_file)], env, 300)
        try:
            if shown.returncode != 0:
                raise ValueError
            pending = pending_changes(json.loads(shown.stdout))
        except ValueError:
            return [f"changes are pending, but tofu show failed (exit {shown.returncode}): {tail(shown.stderr)}"], []
    except subprocess.TimeoutExpired as error:
        return [f"tofu {error.cmd[1]} timed out after {error.timeout:g} s"], []
    listed = pending[:MAX_LISTED] + ([f"and {len(pending) - MAX_LISTED} more"] if len(pending) > MAX_LISTED else [])
    reason = f"{len(pending)} changes pending: run tofu plan with the configuration to see them, and apply from the change's branch"
    return [reason], [clean(line) for line in listed]


# ---------------------------------------------------------------- the check


def cmd_check(env):
    values, problems = read_settings(env)
    if problems:
        return refuse(problems)
    cfg = values
    outcome = env.get("AUTH_OUTCOME", "")
    if outcome == "failure":
        return refuse([
            "Google refused the check's token, so nothing was checked. The check provider's condition admits only "
            "check-play-signing.yml on main of this repository; check PLAY_SIGNING_CHECK_PROVIDER and that the last "
            "apply of the configuration passed. The service account play-signing-checker must exist and allow the check "
            "pool, which the last apply sets up. The step Get the federated Google credentials shows Google's answer."
        ])
    if outcome != "success":
        return refuse([f"The step Get the federated Google credentials did not run ({clean(outcome) or 'no outcome'}), so nothing was checked."])
    api = Api(env.get("AUTH_TOKEN", ""))
    results = {name: ([], "") for name in ROWS}

    settings_reasons = []
    number = None
    project = None
    organisation_reasons = []
    try:
        project = api.get(RESOURCE_MANAGER + cfg["project_id"])
        number = str(project.get("projectNumber", ""))
        if number != cfg["project_number"]:
            settings_reasons.append(
                f"the project number of PLAY_UPLOAD_HSM_PROVIDER is {clean(cfg['project_number'])}, but the project "
                f"{clean(cfg['project_id'])} has {clean(number)}"
            )
    except ApiError as error:
        settings_reasons.append(str(error))
        organisation_reasons.append(str(error))
    results[ROWS[0]] = (settings_reasons, "the variables name the project's resources")
    organisation_detail = "in no organisation"
    if project is not None:
        organisation_reasons, organisation_detail = assert_organisation(project, cfg)
    results[ROWS[2]] = (organisation_reasons, organisation_detail)
    skipped = set()
    if not cfg["organization"]:
        skipped = {ROWS[3], ROWS[4]}
        for row in skipped:
            results[row] = ([], "skipped, no organisation")

    plan_reasons, pending = [], []
    try:
        location = api.get(STORAGE + cfg["state_bucket"]).get("location")
        if not location:
            raise ApiError(f"GET {clean(STORAGE + cfg['state_bucket'])} returned no location")
        plan_reasons, pending = run_plan(cfg, location, api.token)
    except ApiError as error:
        plan_reasons = [f"the state bucket's location could not be read, so the plan did not run: {error}"]
    results[ROWS[1]] = (plan_reasons, "no changes")

    assertions = [
        (ROWS[3], assert_organisation_policy),
        (ROWS[4], assert_organisation_policies),
        (ROWS[5], assert_key),
        (ROWS[6], assert_key_ring_keys),
        (ROWS[7], assert_key_ring_policy),
        (ROWS[8], assert_key_policy),
        (ROWS[9], assert_project_policy),
        (ROWS[10], assert_service_accounts),
        (ROWS[11], assert_signing_pool),
        (ROWS[12], assert_check_pool),
        (ROWS[13], assert_own_rights),
        (ROWS[14], assert_signature_log),
    ]
    for row, function in assertions:
        if row not in skipped:
            results[row] = run_assertion(function, api, cfg)

    failed = [row for row in ROWS if results[row][0]]
    lines = [
        "## Google Cloud setup of the Play upload signing: "
        + (f"failed, {len(failed)} of {len(ROWS)} checks" if failed else "passed"),
        "",
        f"Project {q(cfg['project_id'])} (number {clean(cfg['project_number'])}), key ring {q(cfg['key_ring_name'])}, "
        f"commit {q(env.get('GITHUB_SHA', '')[:12])}.",
        "",
        "| Check | Result | Details |",
        "|---|---|---|",
    ]
    for row in ROWS:
        reasons, detail = results[row]
        icon = "❌" if reasons else "➖" if row in skipped else "✅"
        lines.append(f"| {row} | {icon} | {'<br>'.join(reasons) if reasons else detail} |")
    if pending:
        lines += ["", "Pending changes:", ""] + [f"- {line}" for line in pending]
    summary = "\n".join(lines) + "\n"
    write_summary(summary)
    for row in failed:
        for reason in results[row][0]:
            print(f"{row}: {reason}")
    for line in pending:
        print(f"pending: {line}")
    if failed:
        print(
            f"::error::The Google Cloud setup of the Play upload signing differs from the configuration: {len(failed)} "
            "checks failed. See the job summary."
        )
        return 1
    print("The Google Cloud setup of the Play upload signing is as the configuration describes it.")
    return 0


def main(argv, env=None):
    env = os.environ if env is None else env
    try:
        if len(argv) != 2 or argv[1] not in ("settings", "check"):
            print("usage: check.py settings|check", file=sys.stderr)
            return 1
        return cmd_settings(env) if argv[1] == "settings" else cmd_check(env)
    except Exception as error:  # noqa: BLE001 - the run must end with a message, not a bare trace
        print(f"::error::check-play-signing failed: {clean(error)}")
        traceback.print_exc()
        return 1


if __name__ == "__main__":
    sys.exit(main(sys.argv))
