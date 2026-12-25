# Requirements: cloud-hsm-signing, the upload key in Google Cloud HSM

Related: [design](design.md) ("M*n*", "T*n*") · [tasks](tasks.md) · [spec conventions](../../steering/keltkey-specs.md) · [workflow rules](../../steering/keltkey-workflows.md) · [docs rules](../../steering/keltkey-docs.md) · [prepare-play design](../prepare-play/design.md) · [play-release-build design](../play-release-build/design.md)

## Introduction

Today the job `sign` of `prepare-play.yml` signs the Google Play bundle with the upload keystore, which lies in three
secrets of the GitHub environment `google-play`. Whoever gets those secrets has the upload key.

After this change a second workflow, `prepare-play-hsm.yml`, builds the same bundle and signs it with an upload key
that was created in Google Cloud HSM and cannot be exported. Only the job `sign` of that workflow, in the environment
`google-play` and after the maintainer's approval, can use the key, through GitHub's OIDC token and Workload Identity
Federation. A small OpenTofu/Terraform configuration in the repository creates the key and its permissions, so a
fork can do the same. The maintainer then asks Google Play for an upload key reset to the HSM key. Until Play shows
the new upload key as active, `prepare-play.yml` keeps working unchanged; a later cleanup change removes it.

The maintainer's decisions are M1–M33 in the [design's decision log](design.md#0-decision-log-authority), with the
strength given there. M33 lists the proposals he confirmed (T6, T10 and the owner's signing right in `TECHNICAL.md`).
Everything else in this spec is a proposal (the other T1–T17 and the text marked *proposal*); the maintainer has not
confirmed it. No point is left open.

## Glossary

- **The old workflow:** `.github/workflows/prepare-play.yml`, with `.github/workflows/prepare-play/` and the action
  `.github/actions/sign-bundle/`.
- **The HSM workflow:** `.github/workflows/prepare-play-hsm.yml`, with `.github/workflows/prepare-play-hsm/` and the
  action `.github/actions/sign-bundle-hsm/`.
- **The HSM key:** the Cloud KMS key with protection level HSM that signs bundles of the HSM workflow.
- **The upload certificate:** the self-signed X.509 certificate of the HSM key that Play registers as the upload key
  certificate.
- **The configuration:** the OpenTofu/Terraform configuration in `infra/play-signing/`.
- **The environment:** the GitHub environment `google-play`.
- **Run base:** the repository variable `PLAY_UPLOAD_HSM_RUN_BASE`.
- **Changeover:** the time from the merge of this change until Play shows the HSM key as the active upload key.
- **Certificate mode:** a run of the HSM workflow with the input *certificate* ticked.

## Requirements

Each line names its decision and the decision's strength. A MAY line says what this design does; it is never
enforced.

### Requirement 1: The upload key

1. (M1, MUST) The upload key of the HSM workflow is a key created in Google Cloud's HSM that cannot be exported, so
   it cannot be stolen, only misused.
2. (M15, MAY) The key's algorithm is RSA 4096, PKCS #1 v1.5 with SHA-256. The design states what it verified about
   quantum-safe algorithms (design §14).
3. (M15, MAY) The configuration protects the key against accidental deletion.
4. (M2, MAY) Google Cloud is chosen so that no new authentication path needs hardening: the maintainer's Google
   account that owns the Play developer account is already hardened (Advanced Protection, passkeys only).
   *Proposal (T12):* `TECHNICAL.md` says to create the project signed in with that account.

### Requirement 2: Who can sign

1. (M3, MUST) Of all GitHub jobs, only jobs in the environment, which still need the maintainer's approval, can
   sign with the key (for the project's owner see 4).
2. (M3, MUST) Google Cloud accepts a GitHub token only when the repository id is the configured one, the environment
   is `google-play`, the workflow file is `prepare-play-hsm.yml` and the ref is `refs/heads/main` or starts
   with `refs/heads/diagnostic/` (the environment admits only `diagnostic/‹topic›`, prepare-play M3).
3. (M16, MAY) The signing right is granted to the federated GitHub identity itself; no service account exists.
4. (M17, MAY) The configuration grants the signing right to the federated identity only and to no person;
   `TECHNICAL.md` says so. (M33, MAY) `TECHNICAL.md` also says that the project's owner can still sign
   through the basic role *Owner* (design §3); this is the documented exception to R2.1 (M33).
5. (M18, MAY) Only the HSM workflow's job `sign` may request an OIDC token. (prepare-play M6, MUST, applied to the
   HSM workflow by M18) No job of the HSM workflow has write access to the repository.
6. (M29, MUST) Cloud KMS data-access audit logs are on, so every signature with the key is recorded in Google
   Cloud's audit log.

### Requirement 3: The HSM workflow

1. (M8, MAY) The HSM workflow is a copy of the old workflow with the HSM adjustments applied.
   *Proposal (T17):* unless this spec says otherwise, the decisions of `prepare-play` apply to it with their
   strength: among them M3, M5, M6 and M14 (MUST), M7 (MUST for the summary's content and the link; MAY for the
   rest), M10 and M12 (MAY; MUST where stated) and M4 (MUST NOT).
2. (M21, MAY) The HSM workflow is `.github/workflows/prepare-play-hsm.yml`.
3. (M4, MUST) The job `sign` signs the bundle with the HSM key and references no secret `PLAY_UPLOAD_*` of the
   keystore. *Proposal (T7):* it needs no secret at all.
4. (M19, MAY) The signing uses Google's PKCS #11 library, downloaded on the runner; the repository holds only the
   library's fixed release and SHA-256, and the job refuses a download with another SHA-256. No copy of the library
   is in the repository.
5. (M19, MAY) The job gets its Google credentials either with `google-github-actions/auth`, pinned to a full commit
   SHA, or with the action's own code, as certificate mode builds the certificate in own code (T6). This spec fixes
   neither; the design names its default (design §4.2).
6. (M20, MAY) The signing logic is a new action, `.github/actions/sign-bundle-hsm/`.
7. *Proposal (T4):* a bundle reaches the artifact only when it verifies and has exactly one signer, whose
   certificate equals the configured upload certificate.
8. *Proposal (T4):* the summary of `sign` shows the version, the branch, the upload certificate's CN and SHA-256
   (Play Console format), and that the bundle was signed with the Cloud HSM key.

### Requirement 4: Versions, tags and the release link

1. (M22, MAY) The HSM workflow counts with run base + its own run number wherever the old workflow uses its run
   number: `versionCode` = code offset + run base + run number, n = run base + run number − run offset.
2. *Proposal (T2):* an unset run base counts as 0, without a warning; a run base that is set and is not decimal
   digits only fails the run.
3. (M22, MAY) The HSM workflow's job `version` fails when the latest run number of the old workflow has reached the
   run base.
4. (M22, MAY) With that check passing and the run base above every run number the old workflow reaches, no run of either
   workflow produces a `versionCode` or tag that a run of the other produced. `TECHNICAL.md` states this condition
   and that `VERSION_RUN_OFFSET` and `PLAY_VERSION_CODE_OFFSET` must not change during the changeover.
5. (M23, MAY) The HSM workflow has its own copy of `version.py` and of its test, which name `prepare-play-hsm` in the
   summary, the messages and the release link.
6. (prepare-play M5, MUST) Before the build, a run of the HSM workflow fails when the tag it computed already exists.

### Requirement 5: The upload certificate

1. (M24, MAY) A run in certificate mode, in the environment and with the maintainer's approval, creates the
   self-signed upload certificate with the HSM key once and shows its PEM and SHA-256 in the run's summary.
2. (M26, MAY) Its subject is `CN=‹DEVELOPER_NAME› upload key (Cloud HSM)` and it is valid for 30 years.
3. (M25, MAY) The certificate is kept in the variable `PLAY_UPLOAD_HSM_CERTIFICATE` of the environment, and the
   other HSM settings in variables of the family `PLAY_UPLOAD_HSM_*`.
4. (M33, MAY; details T6) Certificate mode builds the certificate in the action's own code. *Proposal (T6):*
   certificate mode fails, and creates nothing, when the environment's certificate is already set
   and belongs to the key.
5. *Proposal (T4):* a run that builds a bundle fails in `sign`, naming the variable, while the certificate is not
   set or does not belong to the key.

### Requirement 6: The configuration

1. (M6, MAY) Forks can use the HSM path too: the configuration lies in this repository.
2. (M14, MAY) It lies in `infra/play-signing/` and is documented in `TECHNICAL.md`.
3. (M10, MAY) It is plain HCL that both OpenTofu and Terraform accept. CI checks it with OpenTofu; `TECHNICAL.md`
   gives the commands for both tools and says that only OpenTofu is tested by CI.
4. (M12, MAY) The maintainer creates the Google Cloud project and links billing in the console; the configuration
   creates everything inside the project, apart from the bootstrap of 6.8, whose results the configuration then
   manages.
5. (M11, MAY; MUST where stated) The state is kept in a Cloud Storage bucket in the same project, not in a local
   file. The design MUST solve the bootstrap (the bucket has to exist before the state can be kept there); the bucket
   MUST be private, with uniform bucket-level access and object versioning; the steps for a fork MUST be
   documented.
6. (M13, MAY) The location is an input without a default; upstream uses the multi-region `europe`.
7. (M30, MAY) A job of `tests.yml` runs OpenTofu's format check and validation when `infra/play-signing/` changes.
8. (M32, MAY) The bootstrap: the maintainer creates the empty state bucket by hand (one documented `gcloud`
   command) and enables the APIs `serviceusage` and `cloudresourcemanager` by hand. The first `init` uses the bucket
   as backend; there is no override file, no local state and no state migration. The first `apply` imports the
   bucket and the two APIs through `import` blocks, so that mistakes in the manual setup are corrected through HCL.
   The project and its billing link are not imported (6.4).
9. (M32, MUST) The `import` blocks work in both OpenTofu and Terraform.
10. (M32, MAY) The design states what the import cannot correct (the bucket's location, the project id) and
    protects the bucket against destruction like the key; check 443 covers the bootstrap.

### Requirement 7: The old workflow during the changeover

1. (M9, MUST) `prepare-play.yml`, every file in `.github/workflows/prepare-play/` and every file in
   `.github/actions/sign-bundle/` MUST stay byte for byte unchanged.
2. (M8, MAY) The old workflow keeps working, with its secrets, until the cleanup change.

### Requirement 8: Forks

1. (M6, MAY) `FORKING.md` describes the HSM path for a fork that publishes to Google Play.
2. (M27, MAY) `FORKING.md` does not describe the keystore path for a new fork: the keystore path goes away with the
   old workflow.
3. (M7, MAY) A fork that does not publish, and only runs the app on the forker's own device, can use the dev build,
   if the forker consciously decides so. Such a fork can use an unregistered DNS domain, and it does not need the
   HSM. `FORKING.md` says so at the top and in step 1.
4. (M7, MAY) `FORKING.md` recommends a domain name that can never be registered, for example under `.internal`,
   and says that such a fork's own proof-of-possession check fails and that the forker may merge anyway.

### Requirement 9: Documentation

1. (M28, MAY) During the changeover `TECHNICAL.md` *Release procedure (Google Play)* describes `prepare-play-hsm` as
   the path that replaces `prepare-play`, in a subsection *Signing with the Cloud HSM key* (the one-time setup and
   the upload key reset with the reason "migration to HSM") and a list *Changeover*: until Play shows the new upload
   key as active, releases use `prepare-play`; from then on only `prepare-play-hsm`. The existing `prepare-play`
   text stays and gets one sentence that it is replaced after the changeover.
2. (M5, MAY) The upload key reset in Play Console, with the reason "migration to HSM", is the maintainer's manual
   step.
3. *Proposal (T12):* `TESTS.md` lists the checks of design §13; the *Specs* table of `TECHNICAL.md` gets a row for
   this spec.

### Requirement 10: Switch-over and checks

1. (M31, MAY) After the merge: the project and billing, then the configuration; the environment's variables; the
   certificate; one trial run on a branch `diagnostic/‹topic›` whose bundle is not uploaded; the upload key reset;
   releases with `prepare-play` until the new key is active, then with `prepare-play-hsm`; then the cleanup change.
2. (M30, MAY) The action's unit tests replace Google's library and the token exchange with fakes. The first real
   signature is a check for the maintainer after the merge.
3. *Proposal:* every step that only the maintainer can do (Google Cloud, Play Console, GitHub settings, the first
   real run) is a check in `TESTS.md` and in the pull request body.

## Non-functional requirements

1. **Separation (prepare-play, play-release-build M5).** Gradle, its plugins and dependencies and the repository
   checkout never run in the job that can sign.
2. **No key material on the runner (proposal).** No file and no log of a run holds private key material; the
   credentials of `sign` are short-lived and removed at the end of the job.

## Acceptance criteria

1. `git diff 9a02ed5 -- .github/workflows/prepare-play.yml .github/workflows/prepare-play/ .github/actions/sign-bundle/`
   is empty (M9).
2. `python3 .github/workflows/prepare-play-hsm/version-test.py` passes and covers each case of design §12.1, the run
   base and the old workflow's run number included.
3. `.github/workflows/prepare-play-hsm/check-bundle-test.sh` passes.
4. `node --test .github/actions/sign-bundle-hsm/sign-bundle-hsm.test.mjs` passes and covers each case of design
   §12.3, among them: a download with a wrong SHA-256 is refused; a certificate that does not belong to the key
   gives no signed bundle; the certificate built in certificate mode verifies with the key's public key and has the
   subject and validity of M26.
5. `node --test .github/actions/sign-bundle/sign-bundle.test.mjs`, `python3
   .github/workflows/prepare-play/version-test.py` and `.github/workflows/prepare-play/check-bundle-test.sh` still
   pass.
6. In `infra/play-signing/`, `tofu fmt -check -recursive` and, after `tofu init -backend=false`, `tofu validate`
   pass with OpenTofu 1.13.13.
7. `actionlint` (1.7.7 or later, if available) reports nothing for `prepare-play-hsm.yml` and `tests.yml` apart from
   the known message on `$/.github/actions/…`, and the static checks of design §12.2 pass, among them: the only
   permission `write` in `prepare-play-hsm.yml` is `id-token: write` in the job `sign`.
8. The Gradle gate `./gradlew --no-daemon assembleDev testDevDebugUnitTest lintDevDebug` (with `APPLICATION_ID`
   unset) passes.
9. On the pull request, `tests` of `tests.yml` passes with the new jobs of design §8 run and passed.
10. `git diff 9a02ed5 --stat` lists only the files of design §2.
11. After the merge, the maintainer's checks of design §13 pass in the order of M31.
12. `infra/play-signing/` has exactly three `import` blocks (the state bucket, `serviceusage.googleapis.com`,
    `cloudresourcemanager.googleapis.com`), each `id` built only from input variables, and no backend override
    file; `terraform fmt -check` and, after `terraform init -backend=false`, `terraform validate` pass with
    Terraform 1.10 or later (M32 MUST; the lock file change of that `init` is not committed).
13. The static checks of the MUSTs in design §17 pass.

## Out of scope

- The cleanup change. It will: delete `prepare-play.yml`, `.github/workflows/prepare-play/` and
  `.github/actions/sign-bundle/`; have the maintainer delete the secrets `PLAY_UPLOAD_*` of the environment; remove
  the old test jobs `play-version`, `play-bundle-check` and `sign-bundle` from `tests.yml` and `changes.sh`; move the
  HSM workflow to the name `prepare-play.yml` (with its folder), check how GitHub then counts its runs and set the
  offsets so that no `versionCode` or tag repeats; change the configuration's attribute condition, which names the
  workflow file `prepare-play-hsm.yml`, in the same step; and rewrite `TECHNICAL.md` *Release procedure (Google
  Play)*, `FORKING.md` and the notes of `TESTS.md` without the changeover text.
- An automatic upload to Google Play.
- Changes to Gradle, the app, the rulesets and the environment's protection rules.
